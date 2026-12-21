package com.ugcs.geohammer.util;

import javafx.application.Platform;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class Tasks {

    private Tasks() {
    }

    public static RuntimeException toUnchecked(Throwable t) {
        Check.notNull(t);

        return switch (t) {
            case RuntimeException runtimeException -> runtimeException;
            case Error error -> throw error;
            default -> new CompletionException(t);
        };
    }

    public static <T> CompletableFuture<T> submitCompletable(ExecutorService executor, Callable<T> task) {
        Check.notNull(executor);
        Check.notNull(task);

        CompletableFuture<T> completable = new CompletableFuture<>();
        Future<T> future = executor.submit(() -> {
            try {
                T value = task.call();
                completable.complete(value);
                return value;
            } catch (Throwable t) {
                completable.completeExceptionally(t);
                throw t;
            }
        });

        // propagate cancellation back to the worker
        completable.whenComplete((value, t) -> {
            if (completable.isCancelled()) {
                future.cancel(true);
            }
        });

        return completable;
    }

    public static void checkOnFx() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Must be called on the FX thread");
        }
    }

    public static void checkNotOnFx() {
        if (Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Must not be called on the FX thread");
        }
    }

    public static <T> T awaitCompletion(Future<T> future) {
        Check.notNull(future);

        if (!future.isDone()) {
            checkNotOnFx();
        }

        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw toUnchecked(e);
        } catch (ExecutionException e) {
            throw toUnchecked(e.getCause());
        }
    }

    public static <T> T awaitCompletion(Future<T> future, Duration timeout) throws TimeoutException {
        Check.notNull(future);
        Check.notNull(timeout);

        if (!future.isDone()) {
            checkNotOnFx();
        }

        try {
            return future.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw toUnchecked(e);
        } catch (ExecutionException e) {
            throw toUnchecked(e.getCause());
        }
    }

    public static void submitOnFx(Runnable runnable) {
        Check.notNull(runnable);

        if (Platform.isFxApplicationThread()) {
            runnable.run();
        } else {
            Platform.runLater(runnable);
        }
    }

    public static <T> CompletableFuture<T> submitOnFx(Callable<T> task) {
        Check.notNull(task);

        CompletableFuture<T> completable = new CompletableFuture<>();
        submitOnFx(() -> {
            try {
                completable.complete(task.call());
            } catch (Throwable t) {
                completable.completeExceptionally(t);
            }
        });
        return completable;
    }

    public static <T> T submitOnFxAndAwait(Callable<T> task) {
        return awaitCompletion(submitOnFx(task));
    }

    public static <T> T submitOnFxAndAwait(Callable<T> task, Duration timeout) throws TimeoutException {
        return awaitCompletion(submitOnFx(task), timeout);
    }

    public static void submitOnFxAndAwait(Runnable runnable) {
        submitOnFxAndAwait(Executors.callable(runnable, null));
    }

    public static void submitOnFxAndAwait(Runnable runnable, Duration timeout) throws TimeoutException {
        submitOnFxAndAwait(Executors.callable(runnable, null), timeout);
    }
}
