package com.joker.domos.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.example.mvvm.MutableLiveData;
import com.example.mvvm.Observer;

import java.util.concurrent.Executor;

public final class BindingDemo extends Table implements AutoCloseable {
    private final Scene2DBindings.Binding[] bindings;

    public BindingDemo(Skin skin) {
        Executor uiThread = new Executor() {
            @Override
            public void execute(Runnable command) {
                Gdx.app.postRunnable(command);
            }
        };
        final MutableLiveData<Float> hp = new MutableLiveData<Float>(40f, uiThread);
        final MutableLiveData<String> name = new MutableLiveData<String>("Player", uiThread);

        Slider slider = new Slider(0, 100, 1, false, skin);
        final Label hpValue = new Label("", skin);
        TextField input = new TextField("", skin);
        final Label nameValue = new Label("", skin);
        TextButton reset = new TextButton("Reset", skin);
        bindings = new Scene2DBindings.Binding[] {
                Scene2DBindings.slider(hp, slider),
                Scene2DBindings.oneWay(hp, new Observer<Float>() {
                    @Override
                    public void onChanged(Float value) {
                        hpValue.setText("HP: " + value.intValue());
                    }
                }),
                Scene2DBindings.text(name, input),
                Scene2DBindings.oneWay(name, new Observer<String>() {
                    @Override
                    public void onChanged(String value) {
                        nameValue.setText(value);
                    }
                })
        };
        reset.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                hp.setValue(40f);
                name.setValue("Player");
            }
        });

        setFillParent(true);
        defaults().pad(8);
        add(slider).width(240);
        add(hpValue).left().row();
        add(input).width(240);
        add(nameValue).left().row();
        add(reset).colspan(2);
    }

    @Override
    public void close() {
        for (Scene2DBindings.Binding binding : bindings) {
            binding.close();
        }
    }
}
