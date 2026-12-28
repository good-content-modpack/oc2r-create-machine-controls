package com.goodcontent.oc2rmachinecontrols.nativefixture;

/** Run every fixture cleanup step without replacing the original test failure. */
final class FixtureCleanup implements AutoCloseable {
    private final Runnable[] steps;

    FixtureCleanup(Runnable... steps) { this.steps = steps.clone(); }

    @Override public void close() {
        Throwable failure = null;
        for (Runnable step : steps) {
            try { step.run(); }
            catch (RuntimeException | Error problem) {
                if (failure == null) failure = problem;
                else if (failure != problem) failure.addSuppressed(problem);
            }
        }
        if (failure instanceof RuntimeException problem) throw problem;
        if (failure instanceof Error problem) throw problem;
    }
}
