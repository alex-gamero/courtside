package ca.algonquin.courtside.ui;

import javafx.concurrent.Task;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Runs database reads off the JavaFX Application Thread, so the window keeps
 * painting and responding while a screen loads its data.
 *
 * <p>Every job goes to one worker thread, so two reads never use the shared
 * SQLite connection at the same time. The callbacks run back on the JavaFX
 * thread (that's how {@link Task} fires its events), so they can touch the UI.
 */
final class Background {

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "courtside-db");
        thread.setDaemon(true); // don't keep the app alive after the window closes
        return thread;
    });

    private Background() {
    }

    /**
     * Starts {@code work} on the worker thread.
     *
     * @param work      the slow part, for example a DAO query. Must not touch the UI.
     * @param onDone    gets the result on the JavaFX thread
     * @param onError   gets the exception on the JavaFX thread if {@code work} throws
     * @return the task, so a screen can bind a progress indicator to {@code runningProperty()}
     */
    static <T> Task<T> load(Callable<T> work, Consumer<T> onDone, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(event -> onDone.accept(task.getValue()));
        task.setOnFailed(event -> onError.accept(task.getException()));
        WORKER.execute(task);
        return task;
    }

    /** Called when the app closes. */
    static void shutdown() {
        WORKER.shutdownNow();
    }
}
