package com.kw.gdx.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kw.gdx.GameContext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.aggregator.ArgumentAccessException;


public class GameContextTest {
    @Test
    public void testCurrentWithoutStart(){
//        GameContext.start();
//        表示预期抛出的异常类型。
        IllegalStateException illegalStateException = assertThrows(
                IllegalStateException.class,
                () -> GameContext.current()
        );
        System.out.println("x");
        assertEquals(
                "No active GameContext",
                illegalStateException.getMessage()
        );
    }

    @Test
    public void testBindAndGet(){
        GameContext.start();
        GameContext context = GameContext.current();
        context.bind(String.class, new GameContext.Factory<String>() {
            @Override
            public String create() {
                return "test";
            }
        });
        String assertEndStr = context.get(String.class);
        assertEquals("test", assertEndStr);
    }

    /**
     * 测试是不是每次都创建
     */
    @Test
    public void testFactoryCreatesEveryTime(){
        GameContext.start();
        GameContext context = GameContext.current();
        context.bind(Object.class, new GameContext.Factory<Object>() {
            @Override
            public Object create() {
                return new Object();
            }
        });
        Object firstInstance = context.get(Object.class);
        Object secondInstance = context.get(Object.class);
        assertNotSame(firstInstance, secondInstance);
    }

    /**
     * 是否重复绑定
     */
    @Test
    public void testBindDuplicate(){
        GameContext.start();
        GameContext context = GameContext.current();
        context.bind(String.class, new GameContext.Factory<String>() {
            @Override
            public String create() {
                return "test";
            }
        });
        /**
         * 如果抛出的异常不一致，，也不行
         */
        assertThrows(ArgumentAccessException.class, ()->{
            context.bind(String.class, new GameContext.Factory<String>() {
                @Override
                public String create() {
                    return "test";
                }
            });
        });
    }


}
