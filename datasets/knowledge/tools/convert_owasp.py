"""Adapt pinned OWASP Cheat Sheet Series Markdown for knowledge import.

Usage: python3 -I datasets/knowledge/tools/convert_owasp.py SOURCE_MD SOURCE_ID UPSTREAM_NAME OUTPUT_MD

Matches the existing STD-OWASP-001..005 adaptation: image embeds become conversion notes,
relative links resolve against the pinned upstream revision and a provenance footer is appended.
"""

from pathlib import Path
import re
import sys

COMMIT = '28f30c5c8134247c19ae4a0e7c7826365ceb92d7'
BLOB = f'https://github.com/OWASP/CheatSheetSeries/blob/{COMMIT}/cheatsheets/'


def main():
    source, source_id, upstream, output = Path(sys.argv[1]), sys.argv[2], sys.argv[3], Path(sys.argv[4])
    text = source.read_text(encoding='utf-8').replace('\r\n', '\n')
    omitted = 0

    def image(match):
        nonlocal omitted
        omitted += 1
        return f'[Project conversion note: image omitted: {match.group(1) or "figure"}.]'

    text = re.sub(r'!\[([^\]]*)\]\([^)]*\)', image, text)
    text = re.sub(r'\]\((?!https?://|#|mailto:)([^)]+)\)',
                  lambda m: f']({BLOB}{m.group(1)})' if not m.group(1).startswith('../')
                  else f'](https://github.com/OWASP/CheatSheetSeries/blob/{COMMIT}/{m.group(1)[3:]})', text)
    footer = (f'\n\n## Project provenance\n\n{source_id} · OWASP Cheat Sheet Series contributors. Original: '
              f'{BLOB}{upstream}. License: [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). '
              'This adapted copy retains that license. Image assets are omitted and source links are retained.\n')
    output.write_text(text.rstrip('\n') + footer, encoding='utf-8')
    print(output, omitted, 'images omitted')


if __name__ == '__main__':
    main()
