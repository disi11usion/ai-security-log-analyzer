"""Verify the interpreter and the JDK actually used by Maven Wrapper."""

from pathlib import Path
import re
import subprocess
import sys


def check_versions(python, maven_output):
    if not ((3, 15, 2) <= python[:3] < (4, 0, 0)) or python[3] != 'final':
        raise RuntimeError('Expected stable Python >=3.15.2 and <4')
    maven = re.search(r'^Apache Maven (\d+\.\d+\.\d+)(?: |$)', maven_output, re.M)
    if not maven or not (3, 9, 11) <= tuple(map(int, maven[1].split('.'))) < (4, 0, 0):
        raise RuntimeError('Expected stable Maven >=3.9.11 and <4')
    java = re.search(r'^Java version: (25(?:\.\d+)*),', maven_output, re.M)
    if not java:
        raise RuntimeError('Expected Maven to use Java 25')
    return f"Python {'.'.join(map(str, python[:3]))}, Maven {maven[1]}, Java {java[1]}"


if __name__ == '__main__':
    wrapper = 'mvnw.cmd' if sys.platform == 'win32' else './mvnw'
    output = subprocess.check_output([wrapper, '-B', '-v'], cwd=Path(__file__).resolve().parents[1],
                                     text=True, timeout=120)
    print(check_versions(sys.version_info, output))
