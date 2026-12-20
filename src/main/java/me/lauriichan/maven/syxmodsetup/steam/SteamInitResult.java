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

public enum SteamInitResult {
    
    OK(0),
    FAILED(1),
    NO_STEAM_CLIENT(2),
    VERSION_MISMATCH(3);
    
    private static final SteamInitResult[] values = SteamInitResult.values();
    
    public static SteamInitResult byCode(int code) {
        if (code < 0 || code >= values.length) {
            return null;
        }
        return values[code];
    }
    
    private final int code;
    private final String codeName = Helper.formatName(name());
    
    private SteamInitResult(int code) {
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
