import json, collections
d=json.load(open('docs/openapi-vs-frontend.json',encoding='utf-8'))
live={(x['path'],x['method']):x for x in d['live']}; fe={(x['path'],x['method']) for x in d['calls']}
miss=[live[k] for k in live if k not in fe]
for tag, rows in sorted(collections.defaultdict(list, {t:[x for x in miss if x['tag']==t] for t in {x['tag'] for x in miss}}).items()):
    print(f'\n## {tag} ({len(rows)})')
    for x in rows:
        print(f"  {x['method']:6} {x['path']:55} {x['summary']}")
