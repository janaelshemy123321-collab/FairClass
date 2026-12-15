
package com.mycompany.fairclass.web;

class ApiException extends RuntimeException {

    private final int status;

    ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    int getStatus() {
        return status;
    }

    static ApiException notFound(String what) {
        return new ApiException(404, what + " not found");
    }

    static ApiException forbidden() {
        return new ApiException(403, "You are not allowed to do this");
    }
}
