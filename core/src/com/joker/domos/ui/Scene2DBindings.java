package com.joker.domos.ui;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.example.mvvm.MutableLiveData;
import com.example.mvvm.Observer;

import java.util.Objects;
/** Create and close bindings on the Scene2D thread. */
public final class Scene2DBindings {
    private Scene2DBindings() {
    }

    public interface Binding extends AutoCloseable {
        @Override
        void close();
    }

    public static <T> Binding oneWay(final MutableLiveData<T> data, final Observer<T> observer) {
        try {
            data.observe(observer);
        } catch (RuntimeException | Error failure) {
            data.removeObserver(observer);
            throw failure;
        }
        return new Binding() {
            @Override
            public void close() {
                data.removeObserver(observer);
            }
        };
    }

    public static Binding slider(MutableLiveData<Float> data, final Slider slider) {
        return twoWay(data, slider, new Control<Float>() {
            @Override
            public Float read() {
                return slider.getValue();
            }

            @Override
            public void onChanged(Float value) {
                slider.setValue(value == null ? slider.getMinValue() : value);
            }
        });
    }

    public static Binding text(MutableLiveData<String> data, final TextField field) {
        return twoWay(data, field, new Control<String>() {
            @Override
            public String read() {
                return field.getText();
            }

            @Override
            public void onChanged(String value) {
                field.setText(value);
            }
        });
    }

    private interface Control<T> extends Observer<T> {
        T read();
    }

    private static <T> Binding twoWay(final MutableLiveData<T> data, final Actor actor,
                                      final Control<T> control) {
        final boolean[] updatingControl = {false};
        final ChangeListener listener = new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor source) {
                if (source == actor && !updatingControl[0]) {
                    T value = control.read();
                    if (!data.hasValue() || !Objects.equals(data.getValue(), value)) {
                        data.setValue(value);
                    }
                }
            }
        };

        final Binding observation = oneWay(data, new Observer<T>() {
            @Override
            public void onChanged(T value) {
                boolean wasUpdating = updatingControl[0];
                updatingControl[0] = true;
                try {
                    control.onChanged(value);
                } finally {
                    updatingControl[0] = wasUpdating;
                }
            }
        });
        actor.addListener(listener);
        return new Binding() {
            @Override
            public void close() {
                actor.removeListener(listener);
                observation.close();
            }
        };
    }
}
