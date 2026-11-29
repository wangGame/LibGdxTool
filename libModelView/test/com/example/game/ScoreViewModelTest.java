package com.example.game;

import com.example.mvvm.Observer;
import com.example.mvvm.ViewModel;
import com.example.mvvm.ViewModelProvider;
import com.example.mvvm.ViewModelStore;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

import static org.junit.Assert.*;

/** 分数绑定案例：验证状态通知、实例复用和生命周期清理。 */
public class ScoreViewModelTest {
    @Test
    public void scoreBindingReusesViewModelAndReleasesObserversOnClear() {
        ViewModelStore store = new ViewModelStore();
        ViewModelProvider provider = new ViewModelProvider(store, new ViewModelProvider.Factory() {
            @Override
            public <T extends ViewModel> T create(Class<T> modelClass) {
                return modelClass.cast(new ScoreViewModel(Runnable::run));
            }
        });
        ScoreViewModel model = provider.get(ScoreViewModel.class);
        List<Integer> displayedScores = new ArrayList<>();
        model.getScore().observe(displayedScores::add);

        // 界面绑定后立即显示初始分数，后续加分自动刷新。
        assertTrue(model.getScore().hasValue());
        assertEquals(Arrays.asList(0), displayedScores);
        model.addScore(10);
        model.addScore(5);
        assertEquals(Integer.valueOf(15), model.getScore().getValue());
        assertEquals(Arrays.asList(0, 10, 15), displayedScores);

        // 同一个 Store 内重新获取仍保留当前实例和分数。
        assertSame(model, provider.get(ScoreViewModel.class));
        assertFalse(model.isCleared());

        // 销毁持有者后解绑界面；重新获取则创建初始状态的新实例。
        store.clear();
        assertTrue(model.isCleared());
        assertTrue(store.keys().isEmpty());
        model.addScore(100);
        assertEquals(Arrays.asList(0, 10, 15), displayedScores);
        ScoreViewModel recreated = provider.get(ScoreViewModel.class);
        assertNotSame(model, recreated);
        assertEquals(Integer.valueOf(0), recreated.getScore().getValue());
        store.clear();
    }

    @Test
    public void postValueUpdatesScoreOnlyWhenUiExecutorRuns() {
        // 用可控队列模拟 UI 执行器，无需线程等待或图形环境。
        Queue<Runnable> uiTasks = new ArrayDeque<>();
        ScoreViewModel model = new ScoreViewModel(uiTasks::add);
        List<Integer> displayedScores = new ArrayList<>();
        model.getScore().observe(displayedScores::add);

        model.getScore().postValue(20);
        assertEquals(1, uiTasks.size());
        assertEquals(Integer.valueOf(0), model.getScore().getValue());
        assertEquals(Arrays.asList(0), displayedScores);

        uiTasks.remove().run();
        assertTrue(uiTasks.isEmpty());
        assertEquals(Integer.valueOf(20), model.getScore().getValue());
        assertEquals(Arrays.asList(0, 20), displayedScores);
    }

    @Test
    public void removedObserverStopsReceivingScoreUpdates() {
        ScoreViewModel model = new ScoreViewModel(Runnable::run);
        List<Integer> removedScores = new ArrayList<>();
        List<Integer> activeScores = new ArrayList<>();
        Observer<Integer> removedObserver = removedScores::add;
        model.getScore().observe(removedObserver);
        model.getScore().observe(activeScores::add);

        model.addScore(10);
        model.getScore().removeObserver(removedObserver);
        model.addScore(5);

        assertEquals(Arrays.asList(0, 10), removedScores);
        assertEquals(Arrays.asList(0, 10, 15), activeScores);
    }
}
