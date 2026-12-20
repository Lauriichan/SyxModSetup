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

public class DependencyConfig {
    
    public static enum RuntimeVersion {
        
        USE_EXACT("%1$s"),
        USE_AS_MIN("%1$s-*"),
        USE_AS_MIN_WITH_MAX("%1$s-%2$s"),
        DONT_USE("%2$s");
        
        private final String format;
        
        private RuntimeVersion(String format) {
            this.format = format;
        }
        
        public String formatVersion(String runtimeVersion, String customVersion) {
            return format.formatted(runtimeVersion, customVersion);
        }
        
    }
    
    @Parameter(name = "id", required = true)
    public String id;
    
    @Parameter(name = "version", defaultValue = "*", required = false)
    public String version;
    
    @Parameter(name = "runtimeVersion", defaultValue = "USE_AS_MIN", required = false)
    public RuntimeVersion runtimeVersion = RuntimeVersion.USE_AS_MIN;
    
    @Parameter(name = "required", defaultValue = "true", required = false)
    public boolean required = true;

}
