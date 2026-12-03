package com.tarasantoniuk.finance.common;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Starts calls at the same moment on separate threads, each as the current caller and in its own
 * transaction, for tests of row locking.
 */
public final class ConcurrentCalls {

    private static final long TIMEOUT_SECONDS = 30;

    private ConcurrentCalls() {
    }

    /**
     * @return the failures of the calls that threw, in call order
     */
    public static List<Throwable> runTogether(Runnable... calls) throws Exception {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        CyclicBarrier start = new CyclicBarrier(calls.length);
        ExecutorService executor = Executors.newFixedThreadPool(calls.length);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Runnable call : calls) {
                futures.add(executor.submit(() -> asCaller(caller, start, call)));
            }
            List<Throwable> failures = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }

    private static Void asCaller(Authentication caller, CyclicBarrier start, Runnable call) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(caller);
        try {
            start.await();
            call.run();
            return null;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
