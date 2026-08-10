package dev.prguard.github;

import org.junit.jupiter.api.Test;
import org.kohsuke.github.GHPullRequestReviewEvent;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrReviewerTest {

    @Test
    void reviewEvent_게이트_통과시_APPROVE() {
        assertEquals(GHPullRequestReviewEvent.APPROVE, PrReviewer.reviewEvent(true));
    }

    @Test
    void reviewEvent_게이트_실패시_REQUEST_CHANGES() {
        assertEquals(GHPullRequestReviewEvent.REQUEST_CHANGES, PrReviewer.reviewEvent(false));
    }
}
