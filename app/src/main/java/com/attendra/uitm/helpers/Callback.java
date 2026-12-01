package com.attendra.uitm.helpers;

/** Result of an async Firebase call. */
public interface Callback<T> {
    void onSuccess(T result);

    void onError(String message);
}
