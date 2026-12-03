package ca.algonquin.courtside.ui;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the threading rule: slow work runs off the JavaFX thread, and the result comes back on it. */
class BackgroundTest {

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        assertTrue(started.await(10, TimeUnit.SECONDS));
    }

    @Test
    void workRunsOffTheUiThreadAndResultComesBackOnIt() throws Exception {
        CompletableFuture<String> workThread = new CompletableFuture<>();
        CompletableFuture<Boolean> doneOnUiThread = new CompletableFuture<>();

        Platform.runLater(() -> Background.load(() -> {
            workThread.complete(Thread.currentThread().getName());
            Thread.sleep(300); // a slow query; the UI thread stays free the whole time
            return 42;
        }, result -> doneOnUiThread.complete(Platform.isFxApplicationThread() && result == 42),
                error -> doneOnUiThread.completeExceptionally(error)));

        assertEquals("courtside-db", workThread.get(5, TimeUnit.SECONDS));
        assertTrue(doneOnUiThread.get(5, TimeUnit.SECONDS));
    }

    @Test
    void errorsComeBackOnTheUiThread() throws Exception {
        CompletableFuture<Boolean> errorOnUiThread = new CompletableFuture<>();

        Platform.runLater(() -> Background.load(() -> {
            throw new IllegalStateException("database is locked");
        }, result -> errorOnUiThread.complete(false),
                error -> errorOnUiThread.complete(Platform.isFxApplicationThread()
                        && "database is locked".equals(error.getMessage()))));

        assertTrue(errorOnUiThread.get(5, TimeUnit.SECONDS));
    }
}
