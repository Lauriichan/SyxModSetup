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

import java.nio.charset.StandardCharsets;

import com.sun.jna.Native;
import com.sun.jna.Platform;

final class Helper {

    private Helper() {
        throw new UnsupportedOperationException();
    }
    
    public static final int PATH_BYTE_LENGTH = Platform.isWindows() ? 1040 : (Platform.isLinux() ? 4096 : 1024);

    public static String string(byte[] bytes) {
        return Native.toString(bytes, StandardCharsets.UTF_8);
    }
    
    public static String formatName(String name) {
        String[] words = name.split("_");
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i != 0) {
                builder.append(' ');
            }
            String word = words[i];
            builder.append(word.charAt(0));
            builder.append(word.substring(1).toLowerCase());
        }
        return builder.toString();
    }
    
}
