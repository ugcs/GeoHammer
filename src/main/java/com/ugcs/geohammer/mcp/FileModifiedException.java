package com.ugcs.geohammer.mcp;

public class FileModifiedException extends IllegalStateException {

    public FileModifiedException(String path) {
        super("File was modified by another client or in the app since it was last read, "
                + "read it again before writing: " + path);
    }
}
