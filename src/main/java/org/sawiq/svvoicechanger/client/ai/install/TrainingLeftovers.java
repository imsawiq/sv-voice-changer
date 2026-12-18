package org.sawiq.svvoicechanger.client.ai.install;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;
import org.sawiq.svvoicechanger.SvVoiceChanger;

/**
 * Deletes what the engine leaves behind after training a voice: the cut-up
 * recordings, their features and every checkpoint, well over a gigabyte per
 * voice. The engine keeps them all, and players found the folder at 8 GB.
 *
 * <p>Only finished jobs are touched. A stopped or failed one resumes from its
 * checkpoints, so those stay until the player trains it again. The status
 * and log of a finished job stay too: the engine reads the status to report
 * the last job, and the log is what to look at if a voice sounds wrong.</p>
 */
public final class TrainingLeftovers {
    private static final Set<String> KEPT = Set.of("status.json", "train.log");

    private TrainingLeftovers() {
    }

    /** Safe at any time; a file still in use is skipped and goes on the next call. */
    public static void clearFinishedJobs() {
        Path training = EngineFiles.trainingDirectory();
        if (!Files.isDirectory(training)) {
            return;
        }
        try (DirectoryStream<Path> jobs = Files.newDirectoryStream(training, Files::isDirectory)) {
            for (Path job : jobs) {
                if (isFinished(job)) {
                    clear(job);
                }
            }
        } catch (IOException exception) {
            SvVoiceChanger.LOGGER.warn("Could not clear finished training files in {}", training, exception);
        }
    }

    private static boolean isFinished(Path job) {
        try {
            JsonObject status = JsonParser.parseString(
                    Files.readString(job.resolve("status.json"), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement state = status.get("state");
            return state != null && "done".equals(state.getAsString());
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    private static void clear(Path job) throws IOException {
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(job)) {
            for (Path entry : entries) {
                if (!KEPT.contains(entry.getFileName().toString())) {
                    deleteTree(entry);
                }
            }
        }
    }

    private static void deleteTree(Path root) {
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException exception) {
            SvVoiceChanger.LOGGER.debug("Training file still in use, left for later: {}", root, exception);
        }
    }
}
