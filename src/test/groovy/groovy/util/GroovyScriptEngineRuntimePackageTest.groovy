/*
 *  Licensed to the Apache Software Foundation (ASF) under one
 *  or more contributor license agreements.  See the NOTICE file
 *  distributed with this work for additional information
 *  regarding copyright ownership.  The ASF licenses this file
 *  to you under the Apache License, Version 2.0 (the
 *  "License"); you may not use this file except in compliance
 *  with the License.  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied.  See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */
package groovy.util

import org.junit.Test

/**
 * Two scripts in one script root, run by name through one GroovyScriptEngine.
 * The first script uses {@code pkg.First}, the second uses {@code pkg.Second}.
 * Both classes use {@code pkg.View} with the access that their shared package
 * gives them. No source changes between the two runs.
 * <p>
 * Each test first runs both classes from one script, which works. It then runs
 * them from two scripts, which is the same program for the user.
 */
final class GroovyScriptEngineRuntimePackageTest {

    private static final String PACKAGE_SCOPED_VIEW = '@groovy.transform.PackageScope class View { String name() { "view" } }'
    private static final String FIRST = 'class First { static String use() { new View().name() } }'

    private static GroovyScriptEngine engineOver(Map<String, String> classes, Map<String, String> scripts) {
        File root = File.createTempDir()
        root.deleteOnExit()
        new File(root, 'pkg').mkdir()
        classes.each { name, source -> new File(root, "pkg/${name}.groovy").text = "package pkg\n$source" }
        scripts.each { name, source -> new File(root, name).text = source }
        new GroovyScriptEngine([root.toURI().toURL()] as URL[])
    }

    private static void assertSecondWorksAfterFirst(Map<String, String> classes) {
        def oneScript = engineOver(classes, ['both.groovy': 'pkg.First.use() + pkg.Second.use()'])
        assert oneScript.run('both.groovy', new Binding()) == 'viewview'

        def twoScripts = engineOver(classes, ['first.groovy': 'pkg.First.use()', 'second.groovy': 'pkg.Second.use()'])
        assert twoScripts.run('first.groovy', new Binding()) == 'view'
        assert twoScripts.run('second.groovy', new Binding()) == 'view'
    }

    @Test
    void testUntypedUseOfPackagePrivateClass() {
        assertSecondWorksAfterFirst(
            View  : PACKAGE_SCOPED_VIEW,
            First : FIRST,
            Second: 'class Second { static String use() { new View().name() } }')
    }

    @Test
    void testTypedUseOfPackagePrivateClass() {
        assertSecondWorksAfterFirst(
            View  : PACKAGE_SCOPED_VIEW,
            First : FIRST,
            Second: 'class Second { static String use() { View view = new View(); view.name() } }')
    }

    @Test
    void testPackagePrivateSuperclass() {
        assertSecondWorksAfterFirst(
            View  : PACKAGE_SCOPED_VIEW,
            First : FIRST,
            Second: 'class Second extends View { static String use() { new Second().name() } }')
    }

    @Test
    void testStaticallyCompiledUseOfPackagePrivateClass() {
        assertSecondWorksAfterFirst(
            View  : PACKAGE_SCOPED_VIEW,
            First : FIRST,
            Second: '@groovy.transform.CompileStatic class Second { static String use() { new View().name() } }')
    }

    @Test
    void testStaticallyCompiledCallOfPackagePrivateMethod() {
        assertSecondWorksAfterFirst(
            View  : 'class View { @groovy.transform.PackageScope String name() { "view" } }',
            First : FIRST,
            Second: '@groovy.transform.CompileStatic class Second { static String use() { new View().name() } }')
    }

    @Test
    void testStaticallyCompiledCallOfProtectedMethod() {
        assertSecondWorksAfterFirst(
            View  : 'class View { protected String name() { "view" } }',
            First : FIRST,
            Second: '@groovy.transform.CompileStatic class Second { static String use() { new View().name() } }')
    }

    @Test
    void testDependencyOfFirstScriptIsNotCompiledAgainForSecondScript() {
        def engine = engineOver(
            [View: 'class View { }', First: 'class First { static Class use() { View } }', Second: 'class Second { static Class use() { View } }'],
            ['first.groovy': 'pkg.First.use()', 'second.groovy': 'pkg.Second.use()'])
        def view = engine.run('first.groovy', new Binding())
        sleep 200 // longer than the default minimum recompilation interval
        assert engine.run('second.groovy', new Binding()).is(view)
    }
}
