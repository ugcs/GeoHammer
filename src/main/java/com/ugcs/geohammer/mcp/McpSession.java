package com.ugcs.geohammer.mcp;

import com.ugcs.geohammer.util.Check;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class McpSession {

    private final String id;

    private volatile Instant lastActive;

    // file versions as last read by the session, by file path
    private final Map<String, Long> readVersions = new HashMap<>();

    // tools/call requests in progress by request id
    private final Map<String, McpCall> calls = new ConcurrentHashMap<>();

    public McpSession(String id, Instant now) {
        this.id = Check.notNull(id);
        this.lastActive = Check.notNull(now);
    }

    public String getId() {
        return id;
    }

    public void touch(Instant now) {
        lastActive = now;
    }

    // a session is never idle while its calls run, however long they take
    public boolean isIdle(Instant now, Duration timeout) {
        return calls.isEmpty() && Duration.between(lastActive, now).compareTo(timeout) > 0;
    }

    public void startCall(String requestId, McpCall call) {
        calls.put(requestId, call);
    }

    public void finishCall(String requestId) {
        calls.remove(requestId);
        touch(Instant.now());
    }

    // a request that is unknown or already finished is ignored
    public void cancelCall(String requestId) {
        McpCall call = calls.get(requestId);
        if (call != null) {
            call.cancel();
        }
    }

    public synchronized void trackRead(String path, long version) {
        readVersions.put(path, version);
    }

    // a file the session has not read yet can be written without a check
    public synchronized void checkWrite(String path, long version) {
        Long readVersion = readVersions.get(path);
        if (readVersion != null && readVersion != version) {
            throw new FileModifiedException(path);
        }
    }

    public synchronized void removeFile(String path) {
        readVersions.remove(path);
    }

    public synchronized void renameFile(String path, String newPath) {
        Long readVersion = readVersions.remove(path);
        if (readVersion != null) {
            readVersions.put(newPath, readVersion);
        }
    }
}
