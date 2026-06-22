package com.hld.typeahead.exception;

/**
 * Custom runtime exception representing errors in the Search Typeahead System.
 */
public class TypeaheadException extends RuntimeException {

    public TypeaheadException(String message) {
        super(message);
    }

    public TypeaheadException(String message, Throwable cause) {
        super(message, cause);
    }
}
