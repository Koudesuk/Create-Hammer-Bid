package com.koudesuk.createhammerbid.blockentity;

import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.advancement.SimpleAuctionTrigger;
import com.koudesuk.createhammerbid.containment.CapsuleTier;
import com.koudesuk.createhammerbid.containment.ChamberShape;
import com.koudesuk.createhammerbid.containment.ChamberValidator;
import com.koudesuk.createhammerbid.containment.ContainmentRules;
import com.koudesuk.createhammerbid.containment.ProcessMode;
import com.koudesuk.createhammerbid.containment.ProcessState;
import com.koudesuk.createhammerbid.item.SpecimenCapsuleItem;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModTriggers;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.utility.CreateLang;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * State machine of the Containment Chamber. One capsule slot drives everything: an empty
 * capsule starts a capture of the single creature sealed inside the player-built chamber, a
 * filled one a release. Cheap conditions gate the start; the punishing power check happens at
 * completion, so spinning up only for the last tick cannot cheese a capture.
 */
public class ContainmentChamberCoreBlockEntity extends KineticBlockEntity {

    private final ItemStackHandler capsuleInv = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof SpecimenCapsuleItem;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final IItemHandler exposedHandler = new AutomationHandler();

    private ProcessState processState = ProcessState.IDLE;
    private ProcessMode mode = ProcessMode.CAPTURE;
    /**
     * True only for capsules freshly inserted by a player or automation. Result capsules (a
     * filled one after capture, an emptied one after release) sit inert until cycled out, so
     * the machine can never ping-pong between capturing and releasing the same creature.
     */
    private boolean awaitingProcess;
    private int timer;
    private @Nullable UUID targetEntity;
    private @Nullable UUID initiator;
    private int resultTicks;
    private int lastKnownVolume;

    private transient @Nullable ChamberShape cachedShape;
    private transient @Nullable ChamberValidator.Result clientResult;
    private transient long clientShapeTime = Long.MIN_VALUE;

    public ContainmentChamberCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTAINMENT_CHAMBER_CORE.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    public IItemHandler getExposedHandler() {
        return exposedHandler;
    }

    public ProcessState getProcessState() {
        return processState;
    }

    public ItemStack getCapsule() {
        return capsuleInv.getStackInSlot(0);
    }

    private Direction getFacing() {
        return getBlockState().getValue(HorizontalKineticBlock.HORIZONTAL_FACING);
    }

    private int getProcessingSpeed() {
        return Mth.clamp((int) Math.abs(getSpeed() / 16f), 1, 512);
    }

    // ---- Start / stop -------------------------------------------------------------------

    /**
     * Player-hand entry point. The capsule is always accepted into the empty slot; if the
     * chamber is not ready yet (unsealed, no creature, ...) it waits inside as a reserve and
     * the process starts automatically once conditions are met.
     */
    public boolean tryStartProcess(ItemStack capsule, @Nullable Player player) {
        if (processState != ProcessState.IDLE || !getCapsule().isEmpty()) {
            status(player, Component.translatable("message.create_hammer_bid.containment.occupied"));
            return false;
        }
        if (!(capsule.getItem() instanceof SpecimenCapsuleItem))
            return false;
        if (initiator == null && player != null)
            initiator = player.getUUID();
        capsuleInv.setStackInSlot(0, capsule);
        awaitingProcess = true;
        if (!beginProcess(capsule, player)) {
            setChanged();
            sendData();
        }
        return true;
    }

    /**
     * Hand extraction. Pulling the capsule mid-process cancels the process outright — the
     * capsule always wins over the machine.
     */
    public ItemStack ejectCapsule() {
        ItemStack stack = getCapsule();
        if (stack.isEmpty())
            return ItemStack.EMPTY;
        capsuleInv.setStackInSlot(0, ItemStack.EMPTY);
        processState = ProcessState.IDLE;
        awaitingProcess = false;
        targetEntity = null;
        initiator = null;
        setChanged();
        sendData();
        return stack;
    }

    /** Shared validation of chamber + occupant. Sets mode/target/timer and flips to PROCESSING. */
    private boolean beginProcess(ItemStack capsule, @Nullable Player feedback) {
        ChamberValidator.Result result = revalidate();
        if (!result.ok()) {
            status(feedback, problemMessage(result));
            return false;
        }
        ChamberShape shape = result.shape();
        CapsuleTier tier = ((SpecimenCapsuleItem) capsule.getItem()).tier;

        mode = ProcessMode.forCapsule(capsule);
        if (mode == ProcessMode.CAPTURE) {
            List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, shape.toAABB(),
                    e -> ContainmentRules.isCapturable(e) && !e.isPassenger() && !e.isVehicle()
                            && shape.contains(e));
            if (candidates.isEmpty()) {
                status(feedback, Component.translatable("message.create_hammer_bid.containment.no_entity"));
                return false;
            }
            if (candidates.size() > 1) {
                status(feedback, Component.translatable("message.create_hammer_bid.containment.too_many_entities"));
                return false;
            }
            LivingEntity target = candidates.get(0);
            if (ContainmentRules.needsNetherite(target.getType()) && !tier.bossCapable) {
                status(feedback, Component.translatable("message.create_hammer_bid.containment.boss_requires_netherite"));
                return false;
            }
            targetEntity = target.getUUID();
        } else {
            SpecimenData data = capsule.get(ModDataComponents.SPECIMEN_DATA.get());
            EntityType<?> type = data == null ? null : data.type().orElse(null);
            if (type == null) {
                status(feedback, Component.translatable("message.create_hammer_bid.containment.unknown_entity"));
                return false;
            }
            if (!shape.fits(type.getWidth(), type.getHeight())) {
                status(feedback, Component.translatable("message.create_hammer_bid.containment.entity_too_big"));
                return false;
            }
            targetEntity = null;
        }

        processState = ProcessState.PROCESSING;
        timer = Config.CONTAINMENT_BASE_PROCESSING_TICKS.get();
        setChanged();
        sendData();
        return true;
    }

    // ---- Ticking ------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();

        if (processState == ProcessState.SUCCESS || processState == ProcessState.FAILED) {
            if (!level.isClientSide && --resultTicks <= 0) {
                processState = ProcessState.IDLE;
                sendData();
            }
            return;
        }

        if (processState == ProcessState.IDLE) {
            // Only freshly inserted capsules wait for chamber conditions; result capsules
            // (filled by a capture, emptied by a release) stay inert until taken out.
            if (!level.isClientSide && awaitingProcess && !getCapsule().isEmpty()
                    && level.getGameTime() % 20 == 0)
                beginProcess(getCapsule(), null);
            return;
        }

        // PROCESSING
        if (level.isClientSide) {
            // Mirror the server's countdown so the goggle progress moves between the
            // once-a-second authoritative syncs below.
            if (Math.abs(getSpeed()) >= Config.CONTAINMENT_MIN_RPM.get())
                timer = Math.max(timer - getProcessingSpeed(), 0);
            spawnProcessingParticles();
            return;
        }

        // The capsule is the process; if it vanished (automation, commands), so does the process.
        if (!(getCapsule().getItem() instanceof SpecimenCapsuleItem)) {
            processState = ProcessState.IDLE;
            awaitingProcess = false;
            targetEntity = null;
            sendData();
            return;
        }

        if (Math.abs(getSpeed()) < Config.CONTAINMENT_MIN_RPM.get())
            return;

        if (level.getGameTime() % 20 == 0) {
            ChamberValidator.Result result = revalidate();
            if (!result.ok()) {
                abortPreservingCapsule("breached");
                return;
            }
            if (mode == ProcessMode.CAPTURE) {
                LivingEntity target = findTarget(result.shape());
                if (target == null) {
                    abortPreservingCapsule("escaped");
                    return;
                }
            }
            // Timer only syncs on state changes otherwise, leaving goggle progress at 0%.
            sendData();
        }

        timer -= getProcessingSpeed();
        if (timer > 0)
            return;
        finishProcess();
    }

    private @Nullable LivingEntity findTarget(ChamberShape shape) {
        if (targetEntity == null || !(level instanceof ServerLevel serverLevel))
            return null;
        if (!(serverLevel.getEntity(targetEntity) instanceof LivingEntity living))
            return null;
        if (!living.isAlive() || !shape.contains(living))
            return null;
        return living;
    }

    // ---- Completion ---------------------------------------------------------------------

    private void finishProcess() {
        ChamberValidator.Result result = revalidate();
        if (!result.ok()) {
            abortPreservingCapsule("breached");
            return;
        }
        ChamberShape shape = result.shape();
        ItemStack capsule = getCapsule();
        if (!(capsule.getItem() instanceof SpecimenCapsuleItem capsuleItem)) {
            processState = ProcessState.IDLE;
            awaitingProcess = false;
            sendData();
            return;
        }

        if (mode == ProcessMode.CAPTURE)
            finishCapture(shape, capsule, capsuleItem.tier);
        else
            finishRelease(shape, capsule);
    }

    private void finishCapture(ChamberShape shape, ItemStack capsule, CapsuleTier tier) {
        LivingEntity target = findTarget(shape);
        if (target == null) {
            abortPreservingCapsule("escaped");
            return;
        }
        if (target instanceof EnderDragon dragon && dragon.getDragonFight() != null) {
            abortPreservingCapsule("dragon_bound");
            return;
        }

        int required = ContainmentRules.requiredRpm(target.getType());
        if (shape.volume() > ContainmentRules.maxStableVolume(getSpeed())
                || ContainmentRules.capturePower(getSpeed(), tier) < required) {
            failCapture();
            return;
        }

        if (target instanceof Leashable leashable && leashable.getLeashHolder() != null)
            leashable.dropLeash(true, true);

        boolean compressed = ContainmentRules.isOvercompressed(getSpeed(), required);
        SpecimenData data = SpecimenData.of(target, compressed);
        boolean boss = ContainmentRules.needsNetherite(target.getType());
        target.discard();

        ItemStack filled = capsule.copy();
        filled.set(ModDataComponents.SPECIMEN_DATA.get(), data);
        capsuleInv.setStackInSlot(0, filled);

        succeed(SoundEvents.BEACON_ACTIVATE);
        notifyInitiator("captured", data.displayName());
        award(ModTriggers.CAPTURED_SPECIMEN);
        if (boss)
            award(ModTriggers.CAPTURED_BOSS);
        if (compressed)
            award(ModTriggers.OVERCOMPRESSED_SPECIMEN);
    }

    private void finishRelease(ChamberShape shape, ItemStack capsule) {
        SpecimenData data = capsule.get(ModDataComponents.SPECIMEN_DATA.get());
        if (data == null || data.type().isEmpty()) {
            abortPreservingCapsule("unknown_entity");
            return;
        }

        CompoundTag tag = data.entityData().copy();
        tag.putString("id", data.entityTypeId().toString());
        Vec3 anchor = shape.center();
        float yaw = level.random.nextFloat() * 360f;
        Entity released = EntityType.loadEntityRecursive(tag, level, entity -> {
            entity.moveTo(anchor.x, anchor.y, anchor.z, yaw, 0);
            return entity;
        });

        if (released == null || !level.addFreshEntity(released)) {
            // The specimen stays safely in the capsule; nothing is lost.
            processState = ProcessState.FAILED;
            awaitingProcess = false;
            resultTicks = 40;
            notifyInitiator("release_failed", data.displayName());
            sendData();
            return;
        }

        ItemStack emptied = capsule.copy();
        emptied.remove(ModDataComponents.SPECIMEN_DATA.get());
        capsuleInv.setStackInSlot(0, emptied);

        succeed(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value());
        notifyInitiator("released", data.displayName());
        award(ModTriggers.RELEASED_SPECIMEN);
    }

    /** Insufficient power at completion: the capsule shatters. The only punishing outcome. */
    private void failCapture() {
        capsuleInv.setStackInSlot(0, ItemStack.EMPTY);
        processState = ProcessState.FAILED;
        awaitingProcess = false;
        resultTicks = 40;
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1f, 0.7f);
        if (level instanceof ServerLevel serverLevel) {
            Vec3 front = Vec3.atCenterOf(worldPosition.relative(getFacing()));
            serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, front.x, front.y, front.z, 20, 0.4, 0.4, 0.4, 0.02);
        }
        notifyInitiator("capture_failed", null);
        setChanged();
        sendData();
    }

    /** Environmental interruption: never costs the capsule. */
    private void abortPreservingCapsule(String messageKey) {
        processState = ProcessState.IDLE;
        targetEntity = null;
        notifyInitiator(messageKey, null);
        setChanged();
        sendData();
    }

    private void succeed(net.minecraft.sounds.SoundEvent sound) {
        processState = ProcessState.SUCCESS;
        awaitingProcess = false;
        resultTicks = 40;
        targetEntity = null;
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 1f, 1f);
        setChanged();
        sendData();
    }

    // ---- Chamber cache / stress ----------------------------------------------------------

    private ChamberValidator.Result revalidate() {
        ChamberValidator.Result result = ChamberValidator.validate(level, worldPosition, getFacing());
        cachedShape = result.shape();
        int volume = result.ok() ? result.shape().volume() : 0;
        if (volume != lastKnownVolume) {
            lastKnownVolume = volume;
            if (hasNetwork())
                getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
            setChanged();
        }
        return result;
    }

    @Override
    public float calculateStressApplied() {
        float impact = (float) (Config.CONTAINMENT_STRESS_BASE.get()
                + Config.CONTAINMENT_STRESS_PER_BLOCK.get() * lastKnownVolume);
        this.lastStressApplied = impact;
        return impact;
    }

    // ---- Feedback -------------------------------------------------------------------------

    private static String statusKey(ChamberValidator.Problem problem) {
        return switch (problem) {
            case NO_INTERIOR -> "no_interior";
            case NOT_SEALED -> "not_sealed";
            case TOO_SMALL -> "too_small";
            case TOO_LARGE -> "too_large";
            case MULTIPLE_CORES -> "multiple_cores";
            case OK -> "ok";
        };
    }

    /** Validation failures name the offending block position so leaks can actually be found. */
    static Component problemMessage(ChamberValidator.Result result) {
        String key = "message.create_hammer_bid.containment." + statusKey(result.problem());
        BlockPos pos = result.problemPos();
        if (pos == null)
            return Component.translatable(key);
        return Component.translatable(key + "_at", pos.getX(), pos.getY(), pos.getZ());
    }

    private void status(@Nullable Player player, Component message) {
        if (player != null)
            player.displayClientMessage(message, true);
    }

    private void notifyInitiator(String key, @Nullable Component subject) {
        if (initiator == null || level.isClientSide)
            return;
        Player player = level.getPlayerByUUID(initiator);
        if (player == null)
            return;
        Component message = subject == null
                ? Component.translatable("message.create_hammer_bid.containment." + key)
                : Component.translatable("message.create_hammer_bid.containment." + key, subject);
        player.displayClientMessage(message, true);
    }

    private void award(DeferredHolder<CriterionTrigger<?>, SimpleAuctionTrigger> trigger) {
        if (initiator == null || !(level instanceof ServerLevel serverLevel))
            return;
        if (serverLevel.getPlayerByUUID(initiator) instanceof ServerPlayer serverPlayer)
            trigger.get().trigger(serverPlayer);
    }

    // ---- FX -------------------------------------------------------------------------------

    private void spawnProcessingParticles() {
        if (level.random.nextInt(3) != 0)
            return;
        Vec3 front = Vec3.atCenterOf(worldPosition.relative(getFacing()));
        double dx = level.random.nextGaussian() * 0.6;
        double dy = level.random.nextGaussian() * 0.6;
        double dz = level.random.nextGaussian() * 0.6;
        level.addParticle(ParticleTypes.PORTAL, front.x + dx, front.y + dy, front.z + dz, -dx, -dy, -dz);
    }

    // ---- Persistence ------------------------------------------------------------------------

    @Override
    protected void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        compound.putString("ProcessState", processState.name());
        compound.putString("ProcessMode", mode.name());
        compound.putBoolean("Awaiting", awaitingProcess);
        compound.putInt("Timer", timer);
        compound.putInt("ResultTicks", resultTicks);
        compound.putInt("LastVolume", lastKnownVolume);
        compound.put("Capsule", capsuleInv.serializeNBT(registries));
        if (targetEntity != null)
            compound.putUUID("Target", targetEntity);
        if (initiator != null)
            compound.putUUID("Initiator", initiator);
        super.write(compound, registries, clientPacket);
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        processState = ProcessState.byName(compound.getString("ProcessState"));
        mode = ProcessMode.byName(compound.getString("ProcessMode"));
        awaitingProcess = compound.getBoolean("Awaiting");
        timer = compound.getInt("Timer");
        resultTicks = compound.getInt("ResultTicks");
        lastKnownVolume = compound.getInt("LastVolume");
        capsuleInv.deserializeNBT(registries, compound.getCompound("Capsule"));
        targetEntity = compound.hasUUID("Target") ? compound.getUUID("Target") : null;
        initiator = compound.hasUUID("Initiator") ? compound.getUUID("Initiator") : null;
        super.read(compound, registries, clientPacket);
    }

    @Override
    public void destroy() {
        super.destroy();
        ItemStack capsule = getCapsule();
        if (!capsule.isEmpty())
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                    worldPosition.getZ(), capsule);
    }

    // ---- Goggles ---------------------------------------------------------------------------

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        boolean added = super.addToGoggleTooltip(tooltip, isPlayerSneaking);

        ChamberValidator.Result result = clientValidation();
        if (!result.ok()) {
            CreateLang.builder()
                    .add(Component.translatable("gui.create_hammer_bid.goggles.chamber_invalid")
                            .withStyle(ChatFormatting.RED))
                    .forGoggles(tooltip);
            CreateLang.builder()
                    .add(problemMessage(result).copy().withStyle(ChatFormatting.GRAY))
                    .forGoggles(tooltip);
            return true;
        }
        ChamberShape shape = result.shape();

        CreateLang.builder()
                .add(Component.translatable("gui.create_hammer_bid.goggles.chamber_size",
                        shape.sizeX(), shape.sizeY(), shape.sizeZ(), shape.volume()))
                .forGoggles(tooltip);
        CreateLang.builder()
                .add(Component.translatable("gui.create_hammer_bid.goggles.max_stable_volume",
                        ContainmentRules.maxStableVolume(getSpeed()))
                        .withStyle(shape.volume() <= ContainmentRules.maxStableVolume(getSpeed())
                                ? ChatFormatting.GREEN : ChatFormatting.RED))
                .forGoggles(tooltip);
        if (processState == ProcessState.PROCESSING) {
            int base = Config.CONTAINMENT_BASE_PROCESSING_TICKS.get();
            int percent = Mth.clamp((base - timer) * 100 / Math.max(base, 1), 0, 100);
            CreateLang.builder()
                    .add(Component.translatable("gui.create_hammer_bid.goggles.processing", percent)
                            .withStyle(ChatFormatting.AQUA))
                    .forGoggles(tooltip);
        }
        return true;
    }

    /** Client-side chamber check for the goggle overlay, throttled to once a second. */
    private ChamberValidator.Result clientValidation() {
        long time = level.getGameTime();
        if (clientResult == null || time - clientShapeTime >= 20) {
            clientShapeTime = time;
            clientResult = ChamberValidator.validate(level, worldPosition, getFacing());
            cachedShape = clientResult.shape();
        }
        return clientResult;
    }

    // ---- Automation -------------------------------------------------------------------------

    /** Funnels/hoppers may insert one capsule while idle and extract only finished results. */
    private class AutomationHandler implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return getCapsule();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (processState != ProcessState.IDLE || !getCapsule().isEmpty())
                return stack;
            if (!(stack.getItem() instanceof SpecimenCapsuleItem))
                return stack;
            if (!simulate) {
                capsuleInv.setStackInSlot(0, stack.copyWithCount(1));
                awaitingProcess = true;
                sendData();
            }
            ItemStack remainder = stack.copy();
            remainder.shrink(1);
            return remainder;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (processState == ProcessState.PROCESSING || amount <= 0)
                return ItemStack.EMPTY;
            ItemStack capsule = getCapsule();
            if (capsule.isEmpty())
                return ItemStack.EMPTY;
            if (!simulate) {
                capsuleInv.setStackInSlot(0, ItemStack.EMPTY);
                processState = ProcessState.IDLE;
                awaitingProcess = false;
                targetEntity = null;
                sendData();
            }
            return capsule.copy();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof SpecimenCapsuleItem;
        }
    }
}
