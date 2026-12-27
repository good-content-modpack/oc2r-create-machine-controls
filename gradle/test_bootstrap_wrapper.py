"""Source-only wrapper pin checks: python3 -B gradle/test_bootstrap_wrapper.py."""
from pathlib import Path
from runpy import run_path
from unittest import TestCase, main

HERE = Path(__file__).resolve().parent
bootstrap = run_path(str(HERE / 'bootstrap-wrapper.py'))
pinned_version = bootstrap['pinned_version']


class WrapperPinTest(TestCase):
    def test_generated_wrapper_properties_pass(self):
        text = (HERE / 'wrapper/gradle-wrapper.properties').read_text()
        self.assertIn(pinned_version(text), bootstrap['WRAPPERS'])

    def test_trailing_overrides_never_validate_against_an_earlier_pin(self):
        text = (HERE / 'wrapper/gradle-wrapper.properties').read_text().rstrip('\n') + '\n'
        for override in (
            'distributionUrl=https://unreviewed.invalid/gradle.zip',
            'distributionSha256Sum=' + '0' * 64,
            'distributionUrl:https://unreviewed.invalid/gradle.zip',
            ' distributionUrl=https://unreviewed.invalid/gradle.zip',
            r'distribution\u0055rl=https://unreviewed.invalid/gradle.zip',
            'distribution' + '\\' + '\n' + ' Url=https://unreviewed.invalid/gradle.zip',
        ):
            with self.subTest(override=override), self.assertRaises(RuntimeError):
                pinned_version(text + override + '\n')


if __name__ == '__main__':
    main()
