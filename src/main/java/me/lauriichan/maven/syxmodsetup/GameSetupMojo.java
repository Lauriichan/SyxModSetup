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
package me.lauriichan.maven.syxmodsetup;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import me.lauriichan.maven.syxmodsetup.config.GameSetupConfig;
import me.lauriichan.maven.syxmodsetup.config.CustomOptions.CustomOption;

@Mojo(name = "game-setup", defaultPhase = LifecyclePhase.GENERATE_RESOURCES, threadSafe = true, requiresDependencyResolution = ResolutionScope.COMPILE)
public class GameSetupMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", required = true, readonly = true)
    private MavenProject project;

    @Parameter(defaultValue = "${project.build.directory}/songsofsyx", required = true)
    private File gameOutputDir;

    @Parameter(property = "syxmixinloader.gamesetup.skip")
    private boolean skip = false;

    @Parameter
    private GameSetupConfig mod;

    private void ensureCreated() {
        if (mod != null) {
            return;
        }
        mod = new GameSetupConfig();
        mod.name = project.getName();
        mod.description = project.getDescription();
        mod.version = project.getVersion();
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping creation of _Info.txt");
            return;
        }
        ensureCreated();
        doGameSetup(project, mod, gameOutputDir, getLog());
    }

    static void doGameSetup(MavenProject project, GameSetupConfig config, File outputDir, Log log) throws MojoExecutionException {
        String author = config.author;
        if (author == null || author.isBlank()) {
            author = ProjectHelper.authorFromProject(project);
        }

        StringBuilder builder = new StringBuilder();
        builder.append("NAME: \"").append(config.name).append("\",\n");
        builder.append("DESC: \"").append(config.description != null ? config.description : "").append("\",\n");
        builder.append("AUTHOR: \"").append(author != null ? author : "").append("\",\n");
        builder.append("VERSION: \"").append(config.version).append("\",\n");
        builder.append("INFO: \"").append(config.info != null ? config.info : "").append("\",\n");
        builder.append("TEXTURE_CACHE_SIZE: ").append(config.textureCacheSize.size());

        if (config.options != null) {
            ArrayList<CustomOption> options = new ArrayList<>();
            config.options.append(options);
            StringBuilder indent = new StringBuilder();
            boolean doComma = false;
            for (CustomOption option : options) {
                if (doComma) {
                    builder.append(',');
                }
                builder.append('\n').append(indent);
                if (option.key != null) {
                    builder.append(option.key).append(": ");
                }
                doComma = !option.writeToBuilder(indent, builder);
            }
        }
        builder.append(",\n");

        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        File file = new File(outputDir, "_Info.txt");
        try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8, false)) {
            writer.write(builder.toString());
            log.info("Created _Info.txt in '%s'".formatted(outputDir.getPath()));
        } catch (IOException e) {
            throw new MojoExecutionException("Failed to create _Info.txt", e);
        }
    }

}
