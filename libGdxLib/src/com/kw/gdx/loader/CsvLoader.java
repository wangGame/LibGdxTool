package com.kw.gdx.loader;

import com.badlogic.gdx.assets.AssetDescriptor;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.assets.loaders.AsynchronousAssetLoader;
import com.badlogic.gdx.assets.loaders.FileHandleResolver;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.kw.gdx.loader.bean.ArrayResult;
import com.kw.gdx.loader.bean.CsvBeanParamter;
import com.kw.gdx.resource.csvanddata.demo.CsvUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CsvLoader<T> extends AsynchronousAssetLoader<ArrayResult<T>, CsvBeanParamter<T>> {
    private final Map<String, ArrayResult<T>> pendingResults = new ConcurrentHashMap<String, ArrayResult<T>>();

    public CsvLoader(FileHandleResolver resolver) {
        super(resolver);
    }

    @Override
    public void loadAsync(AssetManager manager, String fileName, FileHandle file, CsvBeanParamter<T> parameter) {
        if (parameter == null || parameter.csvBean == null) {
            throw new IllegalArgumentException("CSV bean class is required: " + fileName);
        }
        ArrayResult<T> result = new ArrayResult<T>();
        result.array = CsvUtils.common(file, parameter.csvBean);
        pendingResults.put(fileName, result);
    }

    @Override
    public ArrayResult<T> loadSync(AssetManager manager, String fileName, FileHandle file, CsvBeanParamter<T> parameter) {
        return pendingResults.remove(fileName);
    }

    @Override
    public Array<AssetDescriptor> getDependencies(String fileName, FileHandle file, CsvBeanParamter<T> parameter) {
        return null;
    }
}
