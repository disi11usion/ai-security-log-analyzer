"""Convert an authorized JATS article to Markdown offline, without fetching assets."""

import argparse
from collections import Counter
from pathlib import Path
import re
import xml.etree.ElementTree as ET

XLINK = '{http://www.w3.org/1999/xlink}href'
MEDIA = {'fig', 'fig-group', 'graphic', 'inline-graphic', 'media', 'supplementary-material'}
CONTAINERS = {'sec', 'abstract', 'ack', 'app', 'app-group', 'notes', 'fn-group', 'boxed-text', 'glossary', 'bio'}
LABELS = {'abstract': 'Abstract', 'ack': 'Acknowledgments', 'app-group': 'Appendices',
          'notes': 'Notes', 'fn-group': 'Footnotes', 'glossary': 'Glossary', 'bio': 'Biography'}


def read_article(path):
    root = ET.parse(path).getroot()
    article = root if root.tag.rsplit('}', 1)[-1] == 'article' else root.find('.//{*}article')
    if article is None or article.find('./{*}body') is None:
        raise ValueError('A JATS article with a body is required')
    for node in article.iter():
        node.tag = node.tag.rsplit('}', 1)[-1]
    return article


def plain(node):
    return ' '.join(''.join(node.itertext()).split()) if node is not None else ''


def inline(node):
    if node is None:
        return ''
    tag = node.tag
    if tag == 'alternatives':
        for preferred in ('tex-math', 'math', 'graphic'):
            match = node.find(preferred)
            if match is not None:
                return inline(match)
    if tag == 'math':
        xml = ET.tostring(node, encoding='unicode')
        xml = xml[:-len(node.tail)] if node.tail else xml
        return chr(96) + ' '.join(xml.split()) + chr(96)
    if tag in MEDIA:
        return f'[{tag} asset omitted]'
    content = (node.text or '') + ''.join(inline(child) + (child.tail or '') for child in node)
    if tag == 'tex-math':
        value = content.strip()
        wrapper = re.search(r'\\begin\{document\}(.*?)\\end\{document\}', value, re.S)
        if wrapper:
            value = wrapper.group(1).strip()
        return value if value.startswith('$') else '$' + value + '$'
    if tag == 'person-group':
        return '; '.join(', '.join(filter(None, (plain(name.find('surname')), plain(name.find('given-names')))))
                         if name.tag == 'name' else plain(name) for name in node)
    if tag in ('sup', 'sub'):
        return f'<{tag}>{content}</{tag}>'
    if tag == 'ext-link':
        href = node.get(XLINK, '')
        if href.startswith(('http://', 'https://')) and href.strip() != content.strip():
            return f'{content} ({href})'
    return content


def line(node):
    return re.sub(r'\s+', ' ', inline(node)).strip()


def title(node, fallback=''):
    label = plain(node.find('label'))
    value = line(node.find('title')) or fallback
    return f'{label} {value}' if label and value and not value.startswith(label) else value or label


class Converter:
    def __init__(self):
        self.media = Counter()
        self.omitted_tables = 0
        self.tables = 0
        self.references = 0

    def figure(self, node):
        self.media[node.tag] += 1
        self.media['nested-graphics'] += len(node.findall('.//graphic'))
        label = plain(node.find('label')) or node.get('id') or node.tag
        descriptions = [line(child) for child in node if child.tag in {'caption', 'alt-text', 'long-desc', 'attrib'}]
        return '\n\n'.join(filter(None, (f'**{label}**', *descriptions,
                                         '[Project conversion note: media asset not included.]')))

    def table(self, node):
        label = plain(node.find('label')) or node.get('id') or 'Table'
        caption, foot = line(node.find('caption')), line(node.find('table-wrap-foot'))
        credit = ' '.join(line(item) for item in node.findall('attrib'))
        data = node.find('.//table') if node.tag == 'table-wrap' else node
        if data is None or credit or re.search(r'reprinted|reproduced|adapted from|courtesy|with permission', caption, re.I):
            self.omitted_tables += 1
            body = '[Project conversion note: credited or non-structured table omitted; consult the original.]'
        else:
            rows = []
            for row in data.findall('.//tr'):
                cells = []
                for cell in row:
                    if cell.tag in {'td', 'th'}:
                        value = line(cell).replace('|', r'\|')
                        extent = [f'{key}={cell.get(key)}' for key in ('rowspan', 'colspan') if cell.get(key) not in (None, '1')]
                        cells.append(value + (f' [{"; ".join(extent)}]' if extent else ''))
                if cells:
                    rows.append(cells)
            if rows:
                self.tables += 1
                width = max(map(len, rows))
                if data.find('thead') is None and data.find('.//th') is None:
                    rows.insert(0, [''] * width)
                rows.insert(1, ['---'] * width)
                body = '\n'.join('| ' + ' | '.join(row + [''] * (width - len(row))) + ' |' for row in rows)
            else:
                body = line(data)
        return '\n\n'.join(filter(None, (f'**{label}**', caption, credit, body, foot)))

    def blocks(self, node, depth):
        tag = node.tag
        if tag in CONTAINERS:
            heading = title(node, LABELS.get(tag, ''))
            if heading:
                yield '#' * min(6, depth) + ' ' + heading
            if node.text and node.text.strip():
                yield node.text.strip()
            for child in node:
                if child.tag not in ('title', 'label'):
                    yield from self.blocks(child, depth + 1)
        elif tag in MEDIA:
            yield self.figure(node)
            if tag == 'fig-group':
                for child in node.findall('fig'):
                    yield self.figure(child)
        elif tag in {'table-wrap', 'table'}:
            yield self.table(node)
        elif tag == 'table-wrap-group':
            for child in node:
                yield from self.blocks(child, depth)
        elif tag in {'p', 'fn'} and any(child.tag in MEDIA | {'table-wrap', 'table', 'list'} for child in node):
            buffer = node.text or ''
            for child in node:
                if child.tag in MEDIA | {'table-wrap', 'table', 'list'}:
                    if buffer.strip():
                        yield ' '.join(buffer.split())
                    yield from self.blocks(child, depth)
                    buffer = ''
                else:
                    buffer += inline(child)
                buffer += child.tail or ''
            if buffer.strip():
                yield ' '.join(buffer.split())
        elif tag == 'list':
            ordered = node.get('list-type', 'bullet') != 'bullet'
            if line(node.find('title')):
                yield line(node.find('title'))
            items = []
            for index, child in enumerate(node.findall('list-item'), 1):
                parts = [part.replace('\n', '\n  ') for part in self.container(child, depth)]
                if parts:
                    items.append((f'{index}. ' if ordered else '- ') + '\n  '.join(parts))
            if items:
                yield '\n'.join(items)
        elif tag == 'ref-list':
            yield '## ' + (line(node.find('title')) or 'References')
            for index, ref in enumerate(node.findall('ref'), 1):
                citation = ref.find('mixed-citation')
                if citation is None:
                    citation = ref.find('element-citation')
                    content = ' · '.join(line(child) for child in citation) if citation is not None else ''
                else:
                    content = line(citation)
                self.references += 1
                yield f'[{plain(ref.find("label")) or index}] {content or line(ref)}'
        elif tag in {'code', 'preformat'}:
            code = ''.join(node.itertext()).strip('\n')
            fence = '~' * (1 + max((len(run) for run in re.findall(r'~{3,}', code)), default=3))
            yield f'{fence}\n{code}\n{fence}'
        elif tag not in {'title', 'label'}:
            value = line(node)
            if value:
                yield value

    def container(self, node, depth):
        if node.text and node.text.strip():
            yield node.text.strip()
        for child in node:
            yield from self.blocks(child, depth)
            if child.tail and child.tail.strip():
                yield child.tail.strip()

    def convert(self, article):
        meta = article.find('front/article-meta')
        abstract = [part for node in meta.findall('abstract') for part in self.blocks(node, 2)]
        words = [plain(item) for item in meta.findall('kwd-group/kwd')]
        if words:
            abstract.append('**Keywords:** ' + '; '.join(words))
        groups = [('Abstract and keywords', abstract)]
        for container, label in [(article.find('body'), 'Main text'), (article.find('back'), 'Back matter'),
                                 (article.find('floats-group'), 'Article floats')]:
            if container is not None:
                for child in container:
                    parts = list(self.blocks(child, 2))
                    if parts:
                        groups.append((title(child, label), parts))
        return [(label, parts) for label, parts in groups if parts]


def split_groups(groups, header):
    """Keep source sections together where possible, splitting only between intact blocks."""
    parts, entries, labels = [], [], []

    def fits(blocks):
        value = '\n\n'.join([header, *blocks])
        return len(value) <= 78_000 and len(value.encode()) <= 190_000

    for label, blocks in groups:
        if not fits([*entries, *blocks]) and entries:
            parts.append((labels, entries))
            labels, entries = [], []
        for block in blocks:
            if not fits([block]):
                raise ValueError(f'Oversized block in {label}')
            if entries and not fits([*entries, block]):
                parts.append((labels, entries))
                labels, entries = [], []
            if not labels or labels[-1] != label:
                labels.append(label)
            entries.append(block)
    if entries:
        parts.append((labels, entries))
    return parts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jats', type=Path)
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    article = read_article(args.jats)
    heading = plain(article.find('front/article-meta/title-group/article-title'))
    groups = Converter().convert(article)
    args.destination.write_text('# ' + heading + '\n\n'
                                + '\n\n'.join(block for _, blocks in groups for block in blocks) + '\n',
                                encoding='utf-8')


if __name__ == '__main__':
    main()
