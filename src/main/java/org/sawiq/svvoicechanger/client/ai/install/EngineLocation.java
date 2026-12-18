package org.sawiq.svvoicechanger.client.ai.install;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Which drive the engine is installed on. It takes a few gigabytes, and on a
 * small system drive players need to put it on another one.
 *
 * <p>The choice is a one-line file in the default folder, so the Plasmo Voice
 * and the Simple Voice Chat build, and every game instance, find the same
 * install. The engine always gets a folder of its own on the chosen drive:
 * removing it deletes that folder, and it must never be a drive's root.</p>
 */
public final class EngineLocation {
    private static final String FOLDER_NAME = "VoiceChangerEngine";
    private static final String CHOICE_FILE = "location.txt";

    private EngineLocation() {
    }

    /** A drive the engine can go on, with what is free there right now. */
    public record Place(Path root, String drive, long freeBytes) {
        public boolean isDefault() {
            return this.root.equals(defaultRoot());
        }
    }

    static Path defaultRoot() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData)
                : Path.of(System.getProperty("user.home"), "AppData", "Local");
        return base.resolve(FOLDER_NAME);
    }

    /** The folder the player picked, or the default one in their user profile. */
    static Path root() {
        try {
            Path chosen = Path.of(Files.readString(choiceFile(), StandardCharsets.UTF_8).strip());
            // Anything else is a hand-edited file, and removing the engine
            // would delete whatever folder it names.
            if (chosen.isAbsolute() && chosen.getFileName() != null
                    && chosen.getFileName().toString().equals(FOLDER_NAME)) {
                return chosen;
            }
        } catch (IOException | InvalidPathException ignored) {
            // no choice saved, the usual case
        }
        return defaultRoot();
    }

    public static Place current() {
        Path root = root();
        return new Place(root, driveName(root.getRoot()), freeBytes(root.getRoot()));
    }

    /**
     * The default folder first, then every other drive Windows can write to.
     * Drives that are not ready, such as an empty card reader, are left out.
     */
    public static List<Place> places() {
        Path defaultRoot = defaultRoot();
        List<Place> places = new ArrayList<>();
        places.add(new Place(defaultRoot, driveName(defaultRoot.getRoot()), freeBytes(defaultRoot.getRoot())));
        for (Path drive : FileSystems.getDefault().getRootDirectories()) {
            if (drive.equals(defaultRoot.getRoot())) {
                continue;
            }
            try {
                FileStore store = Files.getFileStore(drive);
                if (!store.isReadOnly()) {
                    places.add(new Place(drive.resolve(FOLDER_NAME), driveName(drive), store.getUsableSpace()));
                }
            } catch (IOException ignored) {
                // not ready
            }
        }
        return places;
    }

    static void choose(Place place) throws IOException {
        if (place.isDefault()) {
            Files.deleteIfExists(choiceFile());
            return;
        }
        Files.createDirectories(defaultRoot());
        Files.writeString(choiceFile(), place.root().toString(), StandardCharsets.UTF_8);
    }

    static Path choiceFile() {
        return defaultRoot().resolve(CHOICE_FILE);
    }

    private static long freeBytes(Path drive) {
        try {
            return Files.getFileStore(drive).getUsableSpace();
        } catch (IOException exception) {
            return 0L;
        }
    }

    /** "D:" for D:\. */
    private static String driveName(Path drive) {
        String name = drive == null ? "" : drive.toString();
        return name.endsWith("\\") ? name.substring(0, name.length() - 1) : name;
    }
}
