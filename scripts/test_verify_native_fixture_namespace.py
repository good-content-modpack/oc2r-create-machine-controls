import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from verify_native_fixture_namespace import (
    ContractError, FILESYSTEM, NAME, NAMES, PACKAGE, verify_compiled_annotation, verify_sources,
)


def fixture_source(name, class_remap='false', count='1', package=PACKAGE):
    filesystem = name == FILESYSTEM
    injector = 'WrapOperation' if filesystem else 'Redirect'
    injector_package = ('com.llamalad7.mixinextras.injector.wrapoperation' if filesystem
                        else 'org.spongepowered.asm.mixin.injection')
    target = ('value = li.cil.oc2.common.bus.device.data.FileSystems.class' if filesystem
              else 'targets = "li.cil.oc2.common.inet.DefaultSessionLayer"')
    return f'''package {package};
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import {injector_package}.{injector};
@Mixin({target}, remap = {class_remap})
public abstract class {name} {{
    @{injector}(at = @At(remap = false), require = {count}, expect = 1, allow = 1)
    private void owned() {{}}
}}
'''


def fixture_javap(name, class_remap='false', count='1'):
    filesystem = name == FILESYSTEM
    injector = ('com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation' if filesystem
                else 'org.spongepowered.asm.mixin.injection.Redirect')
    target = ('value=[class Lli/cil/oc2/common/bus/device/data/FileSystems;]' if filesystem
              else 'targets=["li.cil.oc2.common.inet.DefaultSessionLayer"]')
    return f'''public abstract class {PACKAGE}.{name}
{{
  private void owned();
    RuntimeVisibleAnnotations:
      0: #00()
        {injector}(
          at=[@org.spongepowered.asm.mixin.injection.At(
            remap=false
          )]
          require={count}
          expect=1
          allow=1
        )
}}
RuntimeInvisibleAnnotations:
  0: #00()
    org.spongepowered.asm.mixin.Mixin(
      {target}
      remap={class_remap}
    )
'''


class FixtureNamespaceContractTest(unittest.TestCase):
    def test_optimized_python_still_rejects_invalid_config_and_namespace(self):
        code = '''from verify_native_fixture_namespace import *
failures = 0
for check in (
    lambda: verify_config({'package': 'wrong', 'mixins': NAMES, 'required': True, 'injectors': {'defaultRequire': 1}}),
    lambda: verify_sources({'descendant.java': 'package ' + PACKAGE + '.other;'}, []),
):
    try: check()
    except ContractError: failures += 1
if failures != 2: raise SystemExit('optimized verification accepted invalid input')
'''
        result = subprocess.run([sys.executable, '-O', '-B', '-c', code], cwd=Path(__file__).parent,
                                text=True, capture_output=True)
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_nested_remap_cannot_replace_owner_and_counts_are_exact(self):
        positive = {f'{name}.java': fixture_source(name) for name in NAMES}
        verify_sources(positive, [])
        for bad in (
            fixture_source(NAME, class_remap='true'),
            fixture_source(NAME, count='10'),
            fixture_source(NAME).replace('allow = 1', 'allow = 10'),
        ):
            with self.assertRaises(ContractError):
                verify_sources(positive | {NAME + '.java': bad}, [])

    def test_duplicate_source_basename_cannot_replace_a_required_mixin(self):
        sources = {f'{directory}/{NAME}.java': fixture_source(NAME) for directory in ('first', 'second')}
        with self.assertRaisesRegex(ContractError, 'duplicate'):
            verify_sources(sources, [])

    def test_compiled_annotations_do_not_use_unscoped_substrings(self):
        for name in NAMES:
            verify_compiled_annotation(fixture_javap(name), name)
            for bad in (fixture_javap(name, class_remap='true'), fixture_javap(name, count='10'),
                        fixture_javap(name).replace('allow=1', 'allow=10')):
                with self.assertRaises(ContractError):
                    verify_compiled_annotation(bad, name)

    def test_accepts_jdk_verbose_annotation_layout_on_synthetic_classes(self):
        # Minimal test-only stubs exercise the javap renderer without compiling the actual fixture.
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            inputs = []

            def source(name, content):
                target = root / (name + '.java')
                target.write_text(content, encoding='utf-8')
                inputs.append(str(target))

            source('Mixin', '''package org.spongepowered.asm.mixin;
                public @interface Mixin { Class<?>[] value() default {}; String[] targets() default {};
                    boolean remap() default true; }''')
            source('At', '''package org.spongepowered.asm.mixin.injection;
                public @interface At { boolean remap() default true; }''')
            for name, package in [('Redirect', 'org.spongepowered.asm.mixin.injection'),
                                  ('WrapOperation', 'com.llamalad7.mixinextras.injector.wrapoperation')]:
                source(name, f'''package {package}; import org.spongepowered.asm.mixin.injection.At;
                    public @interface {name} {{ At[] at(); int require(); int expect(); int allow(); }}''')
            source('FileSystems', 'package li.cil.oc2.common.bus.device.data; public class FileSystems {}')
            for name in NAMES:
                source(name, fixture_source(name))
            subprocess.run(['javac', '-proc:none', '-d', str(root), *inputs], check=True, capture_output=True)
            for name in NAMES:
                with self.subTest(name=name):
                    text = subprocess.check_output(['javap', '-p', '-v', '-classpath', str(root), PACKAGE + '.' + name], text=True)
                    verify_compiled_annotation(text, name)


if __name__ == '__main__':
    unittest.main()
