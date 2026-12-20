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
package me.lauriichan.maven.syxmodsetup.config;

import org.apache.maven.plugins.annotations.Parameter;

public class GameSetupConfig {
    
    public static enum TextureCacheSize {
        
        SIZE_4096(4096),
        SIZE_8192(8192),
        SIZE_16384(16384);
        
        private final int size;
        
        private TextureCacheSize(int size) {
            this.size = size;
        }
        
        public int size() {
            return size;
        }
        
    }
    
    @Parameter(name = "name", defaultValue = "${project.name}", required = true)
    public String name;
    
    @Parameter(name = "description", defaultValue = "${project.description}", required = false)
    public String description;
    
    @Parameter(name = "author", required = false)
    public String author;
    
    @Parameter(name = "version", defaultValue = "${project.version}", required = true)
    public String version;
    
    @Parameter(name = "info", required = false)
    public String info;

    @Parameter(name = "textureCacheSize", defaultValue = "SIZE_4096", required = false)
    public TextureCacheSize textureCacheSize = TextureCacheSize.SIZE_4096;
    
    @Parameter(name = "customOptions", required = false)
    public CustomOptions options;
    
}
