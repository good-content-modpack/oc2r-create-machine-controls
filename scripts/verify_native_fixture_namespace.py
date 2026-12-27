#!/usr/bin/env python3
"""Finite owning fixture namespace/source/classfile contract; never starts Minecraft."""
import argparse
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = 'com.goodcontent.oc2rmachinecontrols.nativefixture.mixin'
NAME = 'EchoExecutorMixin'
FILESYSTEM = 'FilesystemDescriptorInventoryMixin'
NAMES = [NAME, FILESYSTEM]
CONFIG = 'oc2r_machine_controls.native_fixture.mixins.json'
REDIRECT = 'org.spongepowered.asm.mixin.injection.Redirect'
WRAP = 'com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation'
MIXIN = 'org.spongepowered.asm.mixin.Mixin'


class ContractError(ValueError):
    pass


def require(condition, message):
    if not condition:
        raise ContractError(message)


def verify_config(config):
    require(config.get('package') == PACKAGE and config.get('mixins') == NAMES
            and config.get('required') is True, 'Required exact owning mixin configuration drift')
    default_require = config.get('injectors', {}).get('defaultRequire')
    require(type(default_require) is int and default_require == 1, 'Required default injector count drift')
    require(not config.get('client') and not config.get('server') and 'refmap' not in config,
            'Unreviewed fixture mixins/refmap; owning target explicitly remap=false')


# Comments and quoted values in these two finite Java sources are not annotation syntax.
JAVA_TOKEN = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*[\s\S]*?\*/')
ANNOTATION_TOKEN = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|[{}\[\](),]')


def java_without_comments(text):
    return JAVA_TOKEN.sub(lambda m: ' ' + '\n' * m[0].count('\n') if m[0].startswith(('//', '/*')) else m[0], text)


def source_annotation(text, name):
    matches = list(re.finditer(r'(?m)^\s*@' + re.escape(name) + r'\s*\(', text))
    require(len(matches) == 1, 'Missing or duplicate owning source annotation: ' + name)
    start = matches[0].end()
    depth = 0
    terms = []
    for token in ANNOTATION_TOKEN.finditer(text, start):
        if token[0] == ')' and depth == 0:
            terms.append(text[start:token.start()]); break
        if token[0] == ',' and depth == 0:
            terms.append(text[start:token.start()]); start = token.end()
        elif token[0] in ('{', '[', '('):
            depth += 1
        elif token[0] in ('}', ']', ')'):
            depth -= 1
    else:
        raise ContractError('Unclosed source annotation: ' + name)
    fields = {}
    for term in terms:
        field, equals, value = term.strip().partition('=')
        field = field.strip()
        require(equals and field and field not in fields, 'Invalid source annotation attribute: ' + name)
        fields[field] = value.strip()
    return fields


def require_flags(mixin, injector):
    require(mixin.get('remap') == 'false', 'Owning class Mixin remap must be false')
    require(all(injector.get(flag) == '1' for flag in ('require', 'expect', 'allow')),
            'Required injector counts must each equal one')
    require(injector.get('remap', 'false') == 'false', 'Injector must not override remap=false')


def verify_sources(sources, reserved):
    found = set()
    for path, source in sources.items():
        text = java_without_comments(source)
        match = re.search(r'(?m)^\s*package\s+([\w.]+)\s*;', text)
        require(match is not None, 'Missing source package: ' + path)
        package = match[1]
        require(not any(package == prefix or package.startswith(prefix + '.') for prefix in reserved),
                'Native fixture entered another reserved Mixin package: ' + path)
        if package != PACKAGE and not package.startswith(PACKAGE + '.'):
            continue
        name = Path(path).stem
        require(package == PACKAGE and name in NAMES and name not in found,
                'Ordinary, duplicate or unconfigured source in reserved package: ' + path)
        declaration = re.search(r'(?m)^\s*public\s+abstract\s+class\s+' + re.escape(name) + r'\b', text)
        require(declaration is not None, 'Missing owning source class: ' + path)
        mixin = source_annotation(text[:declaration.start()], 'Mixin')
        injector = source_annotation(text[declaration.end():], 'Redirect' if name == NAME else 'WrapOperation')
        require_flags(mixin, injector)
        found.add(name)
    require(found == set(NAMES), 'Missing configured fixture Mixin source')


def javap_annotation(text, name):
    match = list(re.finditer(r'(?m)^( +)' + re.escape(name) + r'\(\s*$', text))
    require(len(match) == 1, 'Missing or duplicate compiled annotation: ' + name)
    indent = match[0][1]
    fields = {}
    for line in text[match[0].end():].splitlines():
        if line == indent + ')':
            return fields
        attribute = re.fullmatch(re.escape(indent + '  ') + r'(\w+)=(.*)', line)
        if attribute:
            field, value = attribute.groups()
            require(field not in fields, 'Duplicate compiled annotation attribute: ' + name)
            fields[field] = value
    raise ContractError('Unclosed compiled annotation: ' + name)


def verify_compiled_annotation(text, name):
    parts = re.split(r'(?m)^}[ \t]*$', text, maxsplit=1)
    require(len(parts) == 2, 'Compiled class output missing its class annotation section')
    methods, owner = parts
    mixin = javap_annotation(owner, MIXIN)
    injector = javap_annotation(methods, REDIRECT if name == NAME else WRAP)
    require_flags(mixin, injector)
    if name == NAME:
        require(mixin.get('targets') == '["li.cil.oc2.common.inet.DefaultSessionLayer"]'
                and 'value' not in mixin, 'Compiled echo Mixin target drift')
    else:
        require(mixin.get('value') == '[class Lli/cil/oc2/common/bus/device/data/FileSystems;]'
                and 'targets' not in mixin, 'Compiled filesystem Mixin target drift')


def verify(classes=None, config=None, sources=None, resources=None):
    fixture = ROOT / 'src/nativeFixture'
    config = config if config is not None else json.loads((fixture / 'resources' / CONFIG).read_text())
    verify_config(config)
    if resources:
        processed = json.loads((Path(resources) / CONFIG).read_text())
        verify_config(processed)
        require(processed == config, 'Processed/runtime fixture configuration drift')
    if sources is None:
        sources = {str(p): p.read_text() for p in (fixture / 'java').rglob('*.java')}
    reserved = [json.loads(p.read_text())['package'] for p in (ROOT / 'src/main/resources').glob('*.mixins.json')]
    verify_sources(sources, reserved)
    if classes:
        folder = Path(classes) / PACKAGE.replace('.', '/')
        actual = {str(p.relative_to(folder)) for p in folder.rglob('*.class')}
        require(actual == {name + '.class' for name in NAMES},
                'Ordinary, nested or unconfigured class in reserved package: ' + str(actual))
        for name in NAMES:
            text = subprocess.check_output(['javap', '-p', '-v', '-classpath', str(classes), PACKAGE + '.' + name], text=True)
            verify_compiled_annotation(text, name)
    build = (ROOT / 'build.gradle.kts').read_text()
    require('exclude("**/nativefixture/**", "' + CONFIG + '")' in build, 'Shipping fixture leak guard removed')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--classes')
    parser.add_argument('--resources')
    args = parser.parse_args()
    try:
        verify(args.classes, resources=args.resources)
    except ContractError as failure:
        parser.exit(1, f'{failure}\n')
    print('PASS exact required fixture Mixin/source/reserved descendant/compiled annotation/archive exclusion contract; native application pending')
