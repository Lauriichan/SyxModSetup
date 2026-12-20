/*
 * Copyright 2026 Lauriichan
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package me.lauriichan.maven.syxmodsetup.steam;

import java.util.Map;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;

import me.lauriichan.maven.syxmodsetup.steam.SteamApi.SteamException;

public final class SteamNative implements AutoCloseable {

    final Object lock = new Object();
    
    private final String libName = Platform.isWindows() ? "steam_api64" : "steam_api";
    
    private volatile SteamApi steamApi;
    private volatile ISteamNativeApi nativeApi;
    
    private volatile boolean closed = false;

    public SteamApi newApi(long appId) throws SteamException {
        if (closed) {
            throw new SteamException("Closed");
        }
        if (appId < 0x1 || appId > 0xFFFFFFFFL) {
            throw new SteamException("App ID out of range (0x00000001 - 0xFFFFFFFF)");
        }
        ISteamNativeApi api = initApi();
        synchronized (lock) {
            if (steamApi != null) {
                if (steamApi.appId() == appId) {
                    return steamApi;
                }
                throw new SteamException("There is already an open Steam API for app id '%s'".formatted(steamApi.appId()));
            }
            return steamApi = new SteamApi(this, api, appId);
        }
    }
    
    public boolean isOpen() {
        return !closed;
    }

    private ISteamNativeApi initApi() {
        synchronized (lock) {
            if (nativeApi != null) {
                return nativeApi;
            }
            return nativeApi = Native.load(libName, ISteamNativeApi.class, Map.of(Library.OPTION_STRING_ENCODING, "UTF-8"));
        }
    }

    void apiClosed() {
        synchronized (lock) {
            if (steamApi != null) {
                SteamApi api = steamApi;
                steamApi = null;
                // Double calling is not an issue but safety
                api.close();
                nativeApi.SteamAPI_Shutdown();
            }
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        apiClosed();
        synchronized (lock) {
            if (nativeApi != null) {
                nativeApi = null;
                NativeLibrary.getInstance(libName).close();
            }
        }
    }

}
