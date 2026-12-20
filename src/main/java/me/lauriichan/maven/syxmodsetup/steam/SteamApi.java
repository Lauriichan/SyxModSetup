/*
 * Copyright 2026 Lauriichan Licensed under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * http://www.apache.org/licenses/LICENSE-2.0 Unless required by applicable law
 * or agreed to in writing, software distributed under the License is
 * distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package me.lauriichan.maven.syxmodsetup.steam;

import static me.lauriichan.maven.syxmodsetup.steam.Helper.*;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import com.sun.jna.Pointer;
import com.sun.jna.ptr.ByteByReference;
import com.sun.jna.ptr.LongByReference;

import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.ObjectSets;
import me.lauriichan.maven.syxmodsetup.steam.ISteamNativeApi.SteamStructure;

public final class SteamApi implements AutoCloseable {

    public static record WorkshopItemCreationResult(SteamErrorResult result, long fileId, boolean needsToAcceptLegalAgreement) {}

    public static record WorkshopItemUpdateResult(SteamErrorResult result, long fileId, boolean needsToAcceptLegalAgreement) {}

    public static class WorkshopUpdate {

        private final SteamApi steamApi;
        private final CompletableFuture<WorkshopItemUpdateResult> future;
        private final long updateHandle;

        private final LongByReference processed = new LongByReference(), total = new LongByReference();
        private volatile double completion;

        public WorkshopUpdate(SteamApi steamApi, CompletableFuture<WorkshopItemUpdateResult> future, long updateHandle) {
            this.steamApi = steamApi;
            this.future = future;
            this.updateHandle = updateHandle;
        }

        public CompletableFuture<WorkshopItemUpdateResult> future() {
            return future;
        }
        
        public boolean isDone() {
            return future.isDone();
        }

        public void updateProgress() {
            try {
                steamApi.api().SteamAPI_ISteamUGC_GetItemUpdateProgress(steamApi.steamUGC, updateHandle, processed, total);
            } catch (IllegalStateException ise) {
                processed.setValue(total.getValue());
                completion = 1d;
                return;
            }
            completion = processed.getValue() / (double) total.getValue();
        }

        public long processed() {
            return processed.getValue();
        }

        public long total() {
            return total.getValue();
        }

        public double completion() {
            return completion;
        }

    }

    @SuppressWarnings("serial")
    public static class SteamException extends Exception {

        public SteamException(String message) {
            super(message);
        }

        public SteamException(String message, Throwable cause) {
            super(message, cause);
        }

    }

    private static record Callback<S extends SteamStructure>(CompletableFuture<S> future, S structure, long handle) {

        public void complete() {
            if (future.isDone()) {
                return;
            }
            future.complete(structure);
        }

        @Override
        public final int hashCode() {
            return Long.hashCode(handle);
        }

    }

    @FunctionalInterface
    private static interface ICallbackFunc {

        long create(ISteamNativeApi api);

    }

    private final long appId;

    private final SteamNative steamNative;
    private final WeakReference<ISteamNativeApi> apiRef;

    private final byte[] pathBuffer = new byte[Helper.PATH_BYTE_LENGTH];
    private final Pointer steamApps, steamUGC, steamUtils;

    private final Thread apiThread;
    private final ObjectSet<Callback<?>> callbacks = ObjectSets.synchronize(new ObjectArraySet<>());

    private volatile boolean initialized;

    SteamApi(SteamNative steamNative, ISteamNativeApi api, long appId) throws SteamException {
        this.steamNative = steamNative;
        this.apiRef = new WeakReference<>(api);
        this.appId = appId;
        Path appIdFile = Path.of("steam_appid.txt");
        try {
            Files.writeString(appIdFile, Long.toString(appId), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new SteamException("Failed to write steam_appid.txt", e);
        }
        try {
            byte[] err = new byte[1024];
            int code;
            if ((code = api.SteamAPI_InitFlat(err)) != 0) {
                throw new SteamException("Failed to initialize Steam API (%s): %s".formatted(SteamInitResult.byCode(code), string(err)));
            }
        } finally {
            try {
                Files.deleteIfExists(appIdFile);
            } catch (IOException _ignore) {
            }
        }
        initialized = true;
        steamApps = api.SteamAPI_SteamApps_v008();
        steamUGC = api.SteamAPI_SteamUGC_v021();
        steamUtils = api.SteamAPI_SteamUtils_v010();
        apiThread = new Thread(this::runCallbacks, "SteamAPICallbacks");
        apiThread.setDaemon(true);
        apiThread.start();
    }

    private ISteamNativeApi api() {
        ISteamNativeApi api = apiRef.get();
        if (api == null) {
            throw new IllegalStateException("Steam API is already closed");
        }
        return api;
    }

    public final long appId() {
        return appId;
    }

    public Optional<String> appInstallDir() {
        return appInstallDir(appId);
    }

    public Optional<String> appInstallDir(long appId) {
        int length = api().SteamAPI_ISteamApps_GetAppInstallDir(steamApps, (int) appId, pathBuffer, pathBuffer.length);
        if (length == 0) {
            return Optional.empty();
        }
        return Optional.of(string(pathBuffer));
    }

    public CompletableFuture<WorkshopItemCreationResult> createWorkshopItem() {
        return callback(api -> api.SteamAPI_ISteamUGC_CreateItem(steamUGC, (int) appId, 0 /* Workshop Item */),
            ISteamNativeApi.CreateItemResult::new)
                .thenApply(result -> new WorkshopItemCreationResult(SteamErrorResult.byCode(result.result), result.fileId,
                    result.userNeedsToAcceptWorkshopLegalAgreement != 0));
    }

    public WorkshopUpdate updateWorkshopItem(long fileId, Path contentFolderPath) {
        return updateWorkshopItem(fileId, null, contentFolderPath, null);
    }

    public WorkshopUpdate updateWorkshopItem(long fileId, String title, Path contentFolderPath) {
        return updateWorkshopItem(fileId, title, contentFolderPath, null);
    }

    public WorkshopUpdate updateWorkshopItem(long fileId, Path contentFolderPath, String changeNotes) {
        return updateWorkshopItem(fileId, null, contentFolderPath, changeNotes);
    }

    public WorkshopUpdate updateWorkshopItem(long fileId, String title, Path contentFolderPath,
        String changeNotes) {
        AtomicLong handleRef = new AtomicLong();
        CompletableFuture<WorkshopItemUpdateResult> future = callback(api -> {
            long handle = api.SteamAPI_ISteamUGC_StartItemUpdate(steamUGC, (int) appId, fileId);
            handleRef.set(handle);
            if (title != null) {
                if (!api.SteamAPI_ISteamUGC_SetItemTitle(steamUGC, handle, title)) {
                    throw new IllegalStateException("Failed to set workshop item title '%s' for item '%s'".formatted(title, Long.toUnsignedString(fileId)));
                }
            }
            if (!api.SteamAPI_ISteamUGC_SetItemContent(steamUGC, handle, contentFolderPath.toAbsolutePath().toString())) {
                throw new IllegalStateException("Failed to set workshop item content path '%s' for item '%s'"
                    .formatted(contentFolderPath.toAbsolutePath().toString(), Long.toUnsignedString(fileId)));
            }
            return api.SteamAPI_ISteamUGC_SubmitItemUpdate(steamUGC, handle, changeNotes);
        }, ISteamNativeApi.SubmitItemUpdateResult::new)
            .thenApply(result -> new WorkshopItemUpdateResult(SteamErrorResult.byCode(result.result), result.fileId,
                result.userNeedsToAcceptWorkshopLegalAgreement != 0));
        return new WorkshopUpdate(this, future, handleRef.get());
    }

    private <S extends SteamStructure> CompletableFuture<S> callback(ICallbackFunc call, Supplier<S> supplier) {
        CompletableFuture<S> future = new CompletableFuture<>();
        try {
            callbacks.add(new Callback<>(future, supplier.get(), call.create(api())));
        } catch (RuntimeException ise) {
            future.completeExceptionally(ise);
            return future;
        }
        return future;
    }

    private void runCallbacks() {
        ByteByReference failed = new ByteByReference();
        try {
            while (initialized && !Thread.interrupted()) {
                if (callbacks.isEmpty()) {
                    continue;
                }
                ISteamNativeApi api = api();
                api.SteamAPI_RunCallbacks();
                ObjectIterator<Callback<?>> iter = callbacks.iterator();
                Callback<?> callback;
                while (iter.hasNext()) {
                    callback = iter.next();
                    if (!api.SteamAPI_ISteamUtils_IsAPICallCompleted(steamUtils, callback.handle(), failed)) {
                        continue;
                    }
                    iter.remove();
                    if (failed.getValue() == 0) {
                        if (api.SteamAPI_ISteamUtils_GetAPICallResult(steamUtils, callback.handle(), callback.structure(), callback.structure().size(), callback.structure().id(), failed) && failed.getValue() == 0) {
                            callback.complete();
                            continue;
                        }
                    }
                    callback.future().completeExceptionally(new SteamException("Callback failed (%s)".formatted(
                        SteamCallbackResult.byCode(api.SteamAPI_ISteamUtils_GetAPICallFailureReason(steamUtils, callback.handle())))));
                }
            }
        } catch (IllegalStateException _ignore) {
        }
        for (Callback<?> callback : callbacks) {
            callback.future().completeExceptionally(new IllegalStateException("SteamAPI closed"));
        }
        callbacks.clear();
    }

    @Override
    public void close() {
        synchronized(steamNative.lock) {
            if (!initialized) {
                return;
            }
            initialized = false;
            apiRef.clear();
        }
        steamNative.apiClosed();
    }

}
