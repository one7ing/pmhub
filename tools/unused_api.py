import re
from pathlib import Path
src=Path('pmhub-web/src')
api_files=list((src/'api').rglob('*.js'))
others=[p for p in src.rglob('*') if p.suffix in ('.js','.jsx') and 'api' not in p.parts]
other_text='\n'.join(p.read_text(encoding='utf-8',errors='ignore') for p in others)
for f in api_files:
    txt=f.read_text(encoding='utf-8',errors='ignore')
    ex=re.findall(r'export const (\w+)\s*=',txt)
    unused=[n for n in ex if n not in other_text]
    if unused: print(f.name, ', '.join(unused))
