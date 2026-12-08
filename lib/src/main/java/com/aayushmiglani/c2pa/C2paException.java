package com.aayushmiglani.c2pa;

public class C2paException extends RuntimeException {

    public C2paException(String message) {
        super(message);
    }

    public C2paException(String message, Throwable cause) {
        super(message, cause);
    }
}
