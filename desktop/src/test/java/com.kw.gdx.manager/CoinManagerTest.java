package com.kw.gdx.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class CoinManagerTest {
    @Test
    public void testAdd() {
        System.out.println("执行测试");
    }

//    测试初始金币是否为 100
    @Test
    public void testGetCoin() {
        CoinManager coinManager = new CoinManager();
//        它有一个问题：Java 默认可能关闭断言，需要使用 -ea 参数才能启用。
//        assert coinManager.getCoin() == 100 : "Coin should be 100 initially";
        assertEquals(100, coinManager.getCoin(), 0);
        /**
         * 第三个是误差范围，表示允许的误差范围为 10
         */
        assertEquals(100, coinManager.getCoin(), 10);
    }

//    增加 50 金币后是否为 150
//    调用 add(50)，验证余额。
    @Test
    public void testAddCoin() {
        CoinManager coinManager = new CoinManager();
        coinManager.add(50);
        assertEquals(150, coinManager.getCoin(), 0);
    }

//     消费 30 金币是否成功
//     验证 spend(30) 返回 true。
    @Test
    public void testSpendCoin() {
        CoinManager coinManager = new CoinManager();
        boolean result = coinManager.spend(30);
        assertEquals(true, result);
    }

//     消费后余额是否为 70
//     验证 getCoin()
    @Test
    public void testSpendCoinBalance() {
        CoinManager coinManager = new CoinManager();
        coinManager.spend(30);
        assertEquals(70, coinManager.getCoin(), 0);
    }

//     余额不足时消费是否失败
//    尝试消费 200，验证返回 false。
    @Test
    public void testSpendCoinInsufficient() {
        CoinManager coinManager = new CoinManager();
        boolean result = coinManager.spend(200);
        assertEquals(false, result);
    }

//    消费失败后余额是否不变
    @Test
    public void testSpendCoinBalanceInsufficient() {
        CoinManager coinManager = new CoinManager();
        coinManager.spend(200);
        assertEquals(100, coinManager.getCoin(), 0);
    }

}
