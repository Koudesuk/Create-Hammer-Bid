package com.koudesuk.createhammerbid.network;

import com.simibubi.create.AllSoundEvents;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Tells a player that something did not work. */
public final class PlayerFeedback {
    /** Create plays its "declining boop" one octave down; the sound file itself knows nothing of that. */
    private static final float DENY_PITCH = 0.5F;

    private PlayerFeedback() {}

    /**
     * Shows the reason and plays Create's deny sound: an open screen covers both the chat and the
     * action bar. Only this player hears it, others at the auction are none the wiser. Server side only.
     */
    public static void deny(Player player, Component reason, boolean actionBar) {
        player.displayClientMessage(reason, actionBar);
        player.playNotifySound(AllSoundEvents.DENY.getMainEvent(), SoundSource.PLAYERS, 1, DENY_PITCH);
    }
}
