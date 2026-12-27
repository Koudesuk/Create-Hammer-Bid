package com.koudesuk.createhammerbid.auction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenCustomHashMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;

/**
 * The most recent sales of all auctions and the prices derived from them. Items are told apart by
 * their components, so every enchanted book has a price of its own.
 */
public final class SaleHistory {
    public static final int MAX_RECORDS = 512;
    /** How many sales an average looks back. */
    public static final int AVERAGED_SALES = 10;

    public static final Codec<SaleHistory> CODEC = SaleRecord.CODEC.listOf()
            .xmap(SaleHistory::new, history -> List.copyOf(history.records));

    /** Newest first. */
    private final Deque<SaleRecord> records;

    public SaleHistory() {
        this(List.of());
    }

    private SaleHistory(List<SaleRecord> records) {
        this.records = new ArrayDeque<>(records);
    }

    public void add(SaleRecord sale) {
        records.addFirst(sale);
        while (records.size() > MAX_RECORDS)
            records.removeLast();
    }

    public Optional<MarketPrice> priceOf(ItemStack item) {
        List<SaleRecord> sales = records.stream()
                .filter(sale -> ItemStack.isSameItemSameComponents(sale.item(), item))
                .toList();
        return sales.isEmpty() ? Optional.empty() : Optional.of(summarize(sales));
    }

    /** The items sold most often, ties in favour of the latest sale. */
    public List<MarketPrice> mostTraded(int limit) {
        Map<ItemStack, List<SaleRecord>> byItem =
                new Object2ObjectLinkedOpenCustomHashMap<>(ItemStackLinkedSet.TYPE_AND_TAG);
        for (SaleRecord sale : records)
            byItem.computeIfAbsent(sale.item(), key -> new ArrayList<>()).add(sale);
        return byItem.values().stream()
                .sorted(Comparator.<List<SaleRecord>>comparingInt(List::size).reversed())
                .limit(limit)
                .map(SaleHistory::summarize)
                .toList();
    }

    /**
     * @param sales sales of one item, newest first. Emeralds and diamonds cannot be averaged, so
     *              only sales in the currency of the latest one count.
     */
    private static MarketPrice summarize(List<SaleRecord> sales) {
        SaleRecord latest = sales.getFirst();
        List<SaleRecord> averaged = sales.stream()
                .filter(sale -> ItemStack.isSameItemSameComponents(sale.payment(), latest.payment()))
                .limit(AVERAGED_SALES)
                .toList();
        return new MarketPrice(latest.item(), latest.payment(), unitPrice(averaged), unitPrice(List.of(latest)),
                averaged.size());
    }

    private static double unitPrice(List<SaleRecord> sales) {
        long paid = 0;
        long items = 0;
        for (SaleRecord sale : sales) {
            paid += sale.price();
            items += sale.item().getCount();
        }
        return (double) paid / items;
    }
}
