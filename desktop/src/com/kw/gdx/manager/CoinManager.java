package com.kw.gdx.manager;

public class CoinManager {

    private int coin = 100;

    public int getCoin() {
        return coin;
    }

    public void add(int value) {
        coin += value;
    }

    public boolean spend(int value) {
        if (value <= 0 || coin < value) {
            return false;
        }

        coin -= value;
        return true;
    }
}
