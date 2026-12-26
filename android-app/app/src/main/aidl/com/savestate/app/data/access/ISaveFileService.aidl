package com.savestate.app.data.access;

/**
 * File work done by SaveFileService, in a process started by Shizuku, Shevery or similar.
 * Content travels in small pieces inside the calls: no copy in the shared storage, and
 * every problem comes back to the caller as an IllegalStateException with its reason.
 */
interface ISaveFileService {

    /** Fixed number: the Shizuku server calls it to stop the process. */
    void destroy() = 16777114;

    /**
     * The next entries of a folder, by name, after the name [after] ("" to start).
     * The result is made by FolderPage. A folder that does not exist has no entries.
     */
    byte[] list(String folder, String after) = 1;

    boolean isFolder(String path) = 2;

    /** Epoch milliseconds, 0 when the path does not exist. */
    long lastModified(String path) = 3;

    /** At most [count] bytes from [offset]; an empty result is the end of the file. */
    byte[] read(String path, long offset, int count) = 4;

    /** The first path that cannot be created or replaced, null when all of them can. */
    String firstNotWritable(in String[] paths) = 5;

    /** Empties the file, or creates it (and its folders) so that the emulator can open it. */
    void beginWrite(String path) = 6;

    void write(String path, long offset, in byte[] content) = 7;

    /** Does nothing when the file does not exist. */
    void deleteFile(String path) = 8;
}
