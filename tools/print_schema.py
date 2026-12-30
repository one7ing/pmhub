import json
from pathlib import Path
names=['AchievementSaveDTO','TaskDependencyDTO','TaskDurationDTO','TaskMilestoneDTO','ChangeSaveDTO','ChangeApproveDTO','ChangeSubmitDTO','NotifyTemplate','TemplatePreviewRequest','ProjectCockpitVO','ApplyCockpitVO','AchievementVO','TaskGanttVO','GanttTaskVO','ChangeVO']
for f in ['api-openapi-project.json','api-openapi-workflow.json']:
    doc=json.load(open('docs/'+f,encoding='utf-8'))
    sc=doc.get('components',{}).get('schemas',{})
    for n in names:
        if n in sc:
            print('\n##',n)
            for k,v in (sc[n].get('properties') or {}).items():
                print(' ',k, v.get('type') or v.get('$ref',''), 'fmt',v.get('format',''))
