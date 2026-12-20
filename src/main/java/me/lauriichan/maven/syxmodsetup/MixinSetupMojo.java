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
package me.lauriichan.maven.syxmodsetup;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map.Entry;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import me.lauriichan.laylib.json.IJson;
import me.lauriichan.laylib.json.JsonArray;
import me.lauriichan.laylib.json.JsonObject;
import me.lauriichan.laylib.json.io.JsonParser;
import me.lauriichan.laylib.json.io.JsonSyntaxException;
import me.lauriichan.laylib.json.io.JsonWriter;
import me.lauriichan.maven.syxmodsetup.config.DependencyConfig;
import me.lauriichan.maven.syxmodsetup.config.MixinSetupConfig;

@Mojo(name = "mixin-setup", defaultPhase = LifecyclePhase.GENERATE_RESOURCES, threadSafe = true, requiresDependencyResolution = ResolutionScope.COMPILE)
public class MixinSetupMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", required = true, readonly = true)
    private MavenProject project;

    @Parameter(defaultValue = "${project.build.outputDirectory}/META-INF", required = true)
    private File jsonOutputDir;

    @Parameter(defaultValue = "${project.build.directory}/songsofsyx", required = true)
    private File gameOutputDir;

    @Parameter(property = "syxmixinloader.mixinsetup.skip")
    private boolean skip = false;
    @Parameter(property = "syxmixinloader.gamesetup.skip")
    private boolean gameSkip = false;

    @Parameter
    private MixinSetupConfig mod;

    private static record ModDependency(String version, boolean required) {}

    private void ensureCreated() {
        if (mod != null) {
            return;
        }
        mod = new MixinSetupConfig();
        mod.name = project.getName();
        mod.description = project.getDescription();
        mod.version = project.getVersion();
    }
    
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping creation of mixinmod.json");
            if (gameSkip) {
                getLog().info("Skipping creation of _Info.txt");
                return;
            }
            ensureCreated();
            GameSetupMojo.doGameSetup(project, mod, gameOutputDir, getLog());
            return;
        }
        ensureCreated();
        HashMap<String, String> runtimeDependencies = new HashMap<>();
        if (mod.detectFromRuntimeDependencies) {
            for (Artifact artifact : project.getArtifacts()) {
                String scope = artifact.getScope();
                if (scope == null || !"jar".equals(artifact.getType())
                    || (!scope.contains(Artifact.SCOPE_PROVIDED) && !scope.contains(Artifact.SCOPE_SYSTEM))) {
                    continue;
                }
                File jarFile = artifact.getFile();
                if (jarFile == null || !jarFile.isFile()) {
                    continue;
                }
                try (JarFile jar = new JarFile(jarFile)) {
                    JarEntry jarEntry = jar.getJarEntry("META-INF/mixinmod.json");
                    if (jarEntry == null) {
                        continue;
                    }
                    IJson<?> json;
                    try (InputStream in = jar.getInputStream(jarEntry)) {
                        json = JsonParser.fromStream(in);
                    }
                    if (!json.isObject()) {
                        continue;
                    }
                    String id = json.asJsonObject().getAsString("id");
                    if (id == null || id.isBlank()) {
                        continue;
                    }
                    runtimeDependencies.put(id, artifact.getVersion());
                } catch (IOException | IllegalStateException | JsonSyntaxException _ignore) {
                }
            }
            getLog().info("Found %s mod(s) in runtime dependencies".formatted(runtimeDependencies.size()));
        }
        HashMap<String, ModDependency> dependencies = new HashMap<>();
        if (mod.modDependencies != null) {
            for (DependencyConfig depConfig : mod.modDependencies) {
                if (dependencies.containsKey(depConfig.id)) {
                    getLog().warn("Duplicated mod dependency '%s'".formatted(depConfig.id));
                    continue;
                }
                String version = depConfig.version;
                String runtimeVersion = runtimeDependencies.remove(depConfig.id);
                if (runtimeVersion != null) {
                    switch (depConfig.runtimeVersion) {
                    case DONT_USE:
                        break;
                    case USE_EXACT:
                        version = runtimeVersion;
                        break;
                    default:
                    case USE_AS_MIN:
                        version = runtimeVersion + "-*";
                        break;
                    case USE_AS_MIN_WITH_MAX:
                        version = runtimeVersion + '-' + version;
                        break;
                    }
                }
                dependencies.put(depConfig.id, new ModDependency(version, depConfig.required));
            }
        }
        for (Entry<String, String> entry : runtimeDependencies.entrySet()) {
            dependencies.put(entry.getKey(), new ModDependency(mod.detectedRuntimeVersion.formatVersion(entry.getValue(), "*"),
                mod.detectedRuntimeDependenciesRequired));
        }

        String author = mod.author;
        if (author == null || author.isBlank()) {
            mod.author = author = ProjectHelper.authorFromProject(project);
        }

        String id = mod.id;
        if (id == null || id.isBlank()) {
            if (author != null) {
                id = (author.replace(' ', '_') + '.' + project.getArtifactId()).replace('-', '_');
            } else {
                id = (project.getGroupId() + '.' + project.getArtifactId()).replace('-', '_');
            }
            getLog().info("No MixinMod id set, using '%s' instead".formatted(id));
        }
        
        JsonObject object = new JsonObject();
        object.put("id", id);
        object.put("name", mod.name);
        if (author != null) {
            object.put("author", author);
        }
        object.put("version", mod.version);
        JsonArray dependencyArray = new JsonArray();
        for (Entry<String, ModDependency> dependency : dependencies.entrySet()) {
            JsonObject depObject = new JsonObject();
            depObject.put("id", dependency.getKey());
            depObject.put("version", dependency.getValue().version());
            depObject.put("required", dependency.getValue().required());
            dependencyArray.add(depObject);
        }
        object.put("dependencies", dependencyArray);
        
        if (!jsonOutputDir.exists()) {
            jsonOutputDir.mkdirs();
        }
        File file = new File(jsonOutputDir, "mixinmod.json");
        JsonWriter writer = new JsonWriter();
        writer.setPretty(true);
        try {
            writer.toFile(object, file);
            getLog().info("Created mixinmod.json in '%s'".formatted(jsonOutputDir.getPath()));
        } catch (IOException e) {
            throw new MojoExecutionException("Failed to write mixinmod.json", e);
        }
        
        if (!gameSkip) {
            GameSetupMojo.doGameSetup(project, mod, gameOutputDir, getLog());
        } else {
            getLog().info("Skipping creation of _Info.txt");
        }
    }

}
