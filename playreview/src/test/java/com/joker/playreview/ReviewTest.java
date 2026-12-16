package com.joker.playreview;

import android.app.Activity;
import org.junit.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class ReviewTest {
    @Test
    public void startReviewPage_doesNotStartActivityWhenFinishing() {
        Activity activity = mock(Activity.class);
        when(activity.isFinishing()).thenReturn(true);

        new Review().startReviewPage(activity, "com.example.game");

        verify(activity, never()).startActivity(any());
    }
}
