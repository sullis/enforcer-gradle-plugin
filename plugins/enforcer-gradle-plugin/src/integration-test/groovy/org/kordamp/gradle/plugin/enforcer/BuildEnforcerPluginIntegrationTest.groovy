/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * Copyright 2020-2025 The author and/or original authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.kordamp.gradle.plugin.enforcer

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Unroll

import static org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class BuildEnforcerPluginIntegrationTest extends Specification {
    /**
     * Gradle versions the plugin is certified against. Defaults to one Gradle 8.x and one Gradle 9.x
     * release; override from the build with -DgradleVersionsUnderTest=8.12,9.6 (comma separated).
     */
    static List<String> gradleVersionsUnderTest() {
        String value = System.getProperty('gradleVersionsUnderTest', '8.12,9.6')
        value.split(',')*.trim().findAll { it } as List<String>
    }

    @TempDir
    File testProjectDir

    File buildFile
    File settingsFile

    def setup() {
        buildFile = new File(testProjectDir, 'build.gradle')
        buildFile << """
            plugins {
                id 'base'
            }
        """

        settingsFile = new File(testProjectDir, 'settings.gradle')
        settingsFile << """
            buildscript {
                repositories {
                    gradlePluginPortal()
                    flatDir { dirs ${System.getProperty('jars.dir')} }
                }
                dependencies {
                    classpath "org.kordamp.gradle:enforcer-api:${System.getProperty('project.version')}"
                    classpath "org.kordamp.gradle:enforcer-rules:${System.getProperty('project.version')}"
                    classpath "org.kordamp.gradle:enforcer-gradle-plugin:${System.getProperty('project.version')}"
                    classpath "org.kordamp.gradle:enforcer-gradle-plugin-tests:${System.getProperty('project.version')}"
                    classpath "org.apache.commons:commons-lang3:${System.getProperty('commonsLang3Version')}"
                    classpath "commons-codec:commons-codec:${System.getProperty('commonsCodecVersion')}"
                    classpath "org.apache.maven:maven-artifact:${System.getProperty('mavenVersion')}"
                    classpath "kr.motd.maven:os-maven-plugin:${System.getProperty('osMavenPluginVersion')}"
                }
            }
            apply plugin: 'org.kordamp.gradle.enforcer'
        """
    }

    private GradleRunner runner(String gradleVersion, String... arguments) {
        GradleRunner runner = GradleRunner.create()
            .withGradleVersion(gradleVersion)
            .withProjectDir(testProjectDir)
            .withArguments(arguments)
            .withPluginClasspath()
        runner
    }

    @Unroll
    def "Can disable all enforcer rules (Gradle #gradleVersion)"() {
        given:
        settingsFile << """
            enforce {
                enabled = false
                rule(enforcer.rules.AlwaysFail)
                allprojects {
                    rule(enforcer.rules.AlwaysFail)
                }
            }
        """

        when:
        BuildResult result = runner(gradleVersion, 'clean').build()

        then:
        result.task(':clean').outcome == UP_TO_DATE

        where:
        gradleVersion << gradleVersionsUnderTest()
    }

    @Unroll
    def "Can disable a single enforcer rule (Gradle #gradleVersion)"() {
        given:
        settingsFile << """
            enforce {
                rule(enforcer.rules.AlwaysFail) { r ->
                    r.enabled = false
                }
            }
        """

        when:
        BuildResult result = runner(gradleVersion, 'clean').build()

        then:
        result.task(':clean').outcome == UP_TO_DATE

        where:
        gradleVersion << gradleVersionsUnderTest()
    }

    @Unroll
    def "Can fail a build (Gradle #gradleVersion)"() {
        given:
        settingsFile << """
            enforce {
                rule(enforcer.rules.AlwaysFail)
            }
        """

        when:
        BuildResult result = runner(gradleVersion, 'clean').buildAndFail()

        then:
        result.output.contains("[BEFORE_BUILD] An Enforcer rule has failed")
        result.output.contains("Enforcer rule 'enforcer.rules.AlwaysFail' was triggered.")

        where:
        gradleVersion << gradleVersionsUnderTest()
    }

    @Unroll
    def "Can fail a build fast (Gradle #gradleVersion)"() {
        given:
        settingsFile << """
            enforce {
                failFast = true
                rule(enforcer.rules.AlwaysFail)
                rule(org.kordamp.gradle.plugin.enforcer.Fail)
            }
        """

        when:
        BuildResult result = runner(gradleVersion, 'clean').buildAndFail()

        then:
        result.output.contains("[BEFORE_BUILD] An Enforcer rule has failed")
        result.output.contains("Enforcer rule 'enforcer.rules.AlwaysFail' was triggered.")

        where:
        gradleVersion << gradleVersionsUnderTest()
    }

    @Unroll
    def "Can fail multiple rules in the same phase (Gradle #gradleVersion)"() {
        given:
        settingsFile << """
            enforce {
                failFast = false
                rule(enforcer.rules.AlwaysFail)
                rule(org.kordamp.gradle.plugin.enforcer.Fail)
            }
        """

        when:
        BuildResult result = runner(gradleVersion, 'clean').buildAndFail()

        then:
        result.output.contains('[BEFORE_BUILD] 2 Enforcer rules have failed')
        result.output.contains("Enforcer rule 'enforcer.rules.AlwaysFail' was triggered.")
        result.output.contains("Enforcer rule 'org.kordamp.gradle.plugin.enforcer.Fail' was triggered.")

        where:
        gradleVersion << gradleVersionsUnderTest()
    }

    @Unroll
    def "Verify rule phase configuration (Gradle #gradleVersion)"() {
        given:
        settingsFile << """
            enforce {
                rule(enforcer.rules.BanDuplicateClasses) { r ->
                    r.phases = ['BEFORE_PROJECT']
                }
            }
        """

        when:
        BuildResult result = runner(gradleVersion, 'clean').buildAndFail()

        then:
        result.output.contains("[BEFORE_BUILD] An Enforcer rule has failed")
        result.output.contains("Enforcer rule 'enforcer.rules.BanDuplicateClasses' was triggered.")

        where:
        gradleVersion << gradleVersionsUnderTest()
    }
}
