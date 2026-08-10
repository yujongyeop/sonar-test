package dev.prguard.github;

import dev.prguard.gate.QualityGate.GateResult;
import org.kohsuke.github.GHPullRequestReviewEvent;
import org.kohsuke.github.GHRepository;

import java.io.IOException;

public final class PrReviewer {

    private PrReviewer() {}

    static GHPullRequestReviewEvent reviewEvent(boolean pass) {
        return pass ? GHPullRequestReviewEvent.APPROVE : GHPullRequestReviewEvent.REQUEST_CHANGES;
    }

    public static void submit(GHRepository repo, int prNumber, GateResult gate) throws IOException {
        repo.getPullRequest(prNumber).createReview()
                .body(gate.summaryMarkdown())
                .event(reviewEvent(gate.pass()))
                .create();
    }
}
