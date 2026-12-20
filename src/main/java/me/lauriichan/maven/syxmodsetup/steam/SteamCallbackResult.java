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

public enum SteamCallbackResult {
    
    NONE(-1),
    STEAM_GONE(0),
    NETWORK_FAILURE(1),
    INVALID_HANDLE(2),
    MISMATCHED_CALLBACK(3);
    
    private static final SteamCallbackResult[] values = SteamCallbackResult.values();
    
    public static SteamCallbackResult byCode(int code) {
        if (code < -1 || code >= values.length - 1) {
            return null;
        }
        return values[code + 1];
    }
    
    private final int code;
    private final String codeName = Helper.formatName(name());
    
    private SteamCallbackResult(int code) {
        this.code = code;
    }
    
    public final int code() {
        return code;
    }
    
    public final String codeName() {
        return codeName;
    }
    
    @Override
    public String toString() {
        return "%s %s".formatted(code, codeName);
    }

}
