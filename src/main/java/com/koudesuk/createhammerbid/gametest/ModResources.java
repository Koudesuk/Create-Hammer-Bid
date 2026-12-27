package com.koudesuk.createhammerbid.gametest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.koudesuk.createhammerbid.CreateHammerBid;

import net.neoforged.fml.ModList;

/** Files inside this mod. The test server never loads client assets, so the tests read them as plain files. */
final class ModResources {
    private static final Map<String, JsonObject> TRANSLATIONS = new ConcurrentHashMap<>();

    private ModResources() {}

    /** A path below {@code assets/create_hammer_bid/}. */
    static Path asset(String path) {
        return find("assets", path);
    }

    /** A path below {@code data/create_hammer_bid/}. */
    static Path data(String path) {
        return find("data", path);
    }

    private static Path find(String root, String path) {
        return ModList.get().getModFileById(CreateHammerBid.MODID).getFile()
                .findResource((root + "/" + CreateHammerBid.MODID + "/" + path).split("/"));
    }

    static JsonObject json(Path path) {
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }

    /** All files below {@code folder} whose name ends in {@code extension}. */
    static List<Path> files(Path folder, String extension) {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(file -> file.toString().endsWith(extension)).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + folder, e);
        }
    }

    static JsonObject translations(String language) {
        return TRANSLATIONS.computeIfAbsent(language, name -> json(asset("lang/" + name + ".json")));
    }
}
