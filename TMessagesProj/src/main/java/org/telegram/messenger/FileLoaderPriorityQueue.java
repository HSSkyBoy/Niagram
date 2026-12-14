package org.telegram.messenger;



import java.util.ArrayList;

import top.nkbe.niagram.config.NyaConfig;

public class FileLoaderPriorityQueue {

    public static final int TYPE_SMALL = 0;
    public static final int TYPE_LARGE = 1;
    String name;
    int type;
    int currentAccount;

    public ArrayList<FileLoadOperation> allOperations = new ArrayList<>();
    public ArrayList<FileLoadOperation> tmpListOperations = new ArrayList<>();

    public final static int PRIORITY_VALUE_MAX = (1 << 20);
    public final static int PRIORITY_VALUE_NORMAL = (1 << 16);
    public final static int PRIORITY_VALUE_LOW = 0;

    final DispatchQueue2 workerQueue;

    boolean checkOperationsScheduled = false;
    private final Runnable checkVisibleStoryRunnable = () -> checkLoadingOperations();

    Runnable checkOperationsRunnable = () -> {
        checkLoadingOperationInternal();
        checkOperationsScheduled = false;
    };

    FileLoaderPriorityQueue(int currentAccount, String name, int type, DispatchQueue2 workerQueue) {
        this.currentAccount = currentAccount;
        this.name = name;
        this.type = type;
        this.workerQueue = workerQueue;
    }

    public void add(FileLoadOperation operation) {
        if (operation == null) {
            return;
        }
        int index = -1;
        for (int i = 0; i < allOperations.size(); i++) {
            if (allOperations.get(i) == operation) {
                allOperations.remove(i);
                i--;
            }
        }
        for (int i = 0; i < allOperations.size(); i++) {
            if (operation.getPriority() > allOperations.get(i).getPriority()) {
                index = i;
                break;
            }
        }
        if (index >= 0) {
            allOperations.add(index, operation);
        } else {
            allOperations.add(operation);
        }
    }

    public void cancel(FileLoadOperation operation) {
        cancel(operation, false);
    }

    public void cancel(FileLoadOperation operation, boolean deleteFiles) {
        if (operation == null) {
            return;
        }
        if (allOperations.remove(operation)) {
            operation.cancel(deleteFiles);
        }
    }

    public void checkLoadingOperations() {
        checkLoadingOperations(false);
    }

    public void checkLoadingOperations(boolean immediate) {
        if (immediate) {
            workerQueue.cancelRunnable(checkOperationsRunnable);
            checkOperationsRunnable.run();
            return;
        }
        if (checkOperationsScheduled) {
            return;
        }
        checkOperationsScheduled = true;
        workerQueue.cancelRunnable(checkOperationsRunnable);
        workerQueue.postRunnable(checkOperationsRunnable, 20);
    }

    private void checkLoadingOperationInternal() {
        int defaultMax = type == TYPE_LARGE
                ? MessagesController.getInstance(currentAccount).config.largeQueueMaxActiveOperations.get()
                : MessagesController.getInstance(currentAccount).config.smallQueueMaxActiveOperations.get();
        int configuredMax = NyaConfig.maxConcurrentDownloads.Int();
        int max;
        if (configuredMax <= 0) {
            max = Integer.MAX_VALUE;
        } else if (type == TYPE_LARGE) {
            max = configuredMax;
        } else {
            max = Math.max(configuredMax, defaultMax);
        }
        tmpListOperations.clear();
        // Until the visible story can be shown, other large downloads wait, as they would share its bandwidth.
        FileLoadOperation visibleStory = null;
        if (type == TYPE_LARGE && !allOperations.isEmpty()) {
            FileLoadOperation first = allOperations.get(0);
            if (first.isStory && first.getPriority() >= PRIORITY_VALUE_MAX && !first.preFinished && !first.hasStoryStartData()) {
                visibleStory = first;
                workerQueue.cancelRunnable(checkVisibleStoryRunnable);
                workerQueue.postRunnable(checkVisibleStoryRunnable, 250);
            }
        }
        if (visibleStory != null) {
            for (int i = 0; i < allOperations.size(); i++) {
                FileLoadOperation operation = allOperations.get(i);
                if (operation == visibleStory || (operation.parentObject == visibleStory.parentObject && DownloadSpeedEstimator.isFast())) {
                    if (!operation.preFinished) {
                        tmpListOperations.add(operation);
                    }
                } else if (operation.wasStarted()) {
                    operation.pause();
                }
            }
            for (int i = 0; i < tmpListOperations.size(); i++) {
                tmpListOperations.get(i).start();
            }
            return;
        }

        for (int i = 0; i < allOperations.size() && tmpListOperations.size() < max; i++) {
            FileLoadOperation operation = allOperations.get(i);
            if (!operation.preFinished && operation.getPriority() == Integer.MAX_VALUE) {
                tmpListOperations.add(operation);
            }
        }
        for (int i = 0; i < allOperations.size() && tmpListOperations.size() < max; i++) {
            FileLoadOperation operation = allOperations.get(i);
            if (!operation.preFinished && operation.wasStarted() && !tmpListOperations.contains(operation)) {
                tmpListOperations.add(operation);
            }
        }
        for (int i = 0; i < allOperations.size(); i++) {
            FileLoadOperation operation = allOperations.get(i);
            if (operation.preFinished || tmpListOperations.contains(operation)) {
                continue;
            }
            if (tmpListOperations.size() < max) {
                tmpListOperations.add(operation);
            } else if (operation.wasStarted()) {
                operation.pause();
            }
        }
        for (int i = 0; i < tmpListOperations.size(); i++) {
            tmpListOperations.get(i).start();
        }
    }

    public boolean remove(FileLoadOperation operation) {
        if (operation == null) {
            return false;
        }
        return allOperations.remove(operation);
    }

    public int getCount() {
        return allOperations.size();
    }

    public int getPosition(FileLoadOperation fileLoadOperation) {
        return allOperations.indexOf(fileLoadOperation);
    }
}
