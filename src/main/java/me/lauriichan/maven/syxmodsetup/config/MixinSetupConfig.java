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

import me.lauriichan.maven.syxmodsetup.config.DependencyConfig.RuntimeVersion;

public class MixinSetupConfig extends GameSetupConfig {

    @Parameter(name = "id", required = false)
    public String id;
    
    @Parameter(name = "modDependencies", required = false)
    public DependencyConfig[] modDependencies;
    
    @Parameter(name = "detectFromRuntimeDependencies", defaultValue = "true", required = false)
    public boolean detectFromRuntimeDependencies = true;
    
    @Parameter(name = "detectedRuntimeDependenciesRequired", defaultValue = "false", required = false)
    public boolean detectedRuntimeDependenciesRequired = false;
    
    @Parameter(name = "detectedRuntimeVersion", defaultValue = "USE_AS_MIN", required = false)
    public RuntimeVersion detectedRuntimeVersion = RuntimeVersion.USE_AS_MIN;
    
}
