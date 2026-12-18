#!/usr/bin/env python3
"""Guarded DEV-only, insert-only importer for the seven 2026-12-02 Scripture drafts.
prepare -> validate -> apply -> cleanup. Runs inside DEV's VPC; never opens RDS networking.
Uses the existing DEV execution role and only its DB secret. Never prints credentials/URLs.
"""
import argparse,base64,hashlib,json,os,pathlib,subprocess,tempfile,time,urllib.request,uuid,zipfile
ROOT=pathlib.Path(__file__).resolve().parents[2]
PACK=ROOT/'docs/sleep-stories/scripture/collection-2026-12-02'
ACCOUNT='160885294528';REGION='us-east-1';BUCKET=f'cdk-hnb659fds-assets-{ACCOUNT}-{REGION}'
FAMILY='sanctuary-dev-scripture-content-import'
SLUGS=['keeper-of-the-night','at-night-in-the-house-of-the-lord','known-and-held','my-soul-rests-in-god','lilies-of-the-field','peace-i-leave-with-you','remain-in-my-love']
p=argparse.ArgumentParser();p.add_argument('action',choices=['prepare','validate','apply','cleanup']);p.add_argument('--state',required=True,type=pathlib.Path);a=p.parse_args()
def aws(service,operation,**values):
 r=subprocess.run(['aws',service,operation,'--region',REGION,'--output','json','--cli-input-json',json.dumps(values)],capture_output=True,text=True)
 if r.returncode:raise RuntimeError(f'AWS operation failed: {service} {operation} (details suppressed to protect temporary credentials)')
 return json.loads(r.stdout) if r.stdout.strip() else {}
identity=aws('sts','get-caller-identity');assert identity['Account']==ACCOUNT,'Wrong AWS account'
def save(state):
 a.state.write_text(json.dumps(state));os.chmod(a.state,0o600)
if a.action=='prepare':
 assert not a.state.exists(),'State file already exists'
 data=json.loads((PACK/'admin-upload-manifest.json').read_text());entries=data['entries']
 assert [x['slug'] for x in entries]==SLUGS
 svc=aws('ecs','describe-services',cluster='sanctuary-dev',services=['sanctuary-api-dev'])['services'][0]
 td=aws('ecs','describe-task-definition',taskDefinition=svc['taskDefinition'])['taskDefinition']
 assert td['family']=='sanctuary-dev-sanctuary-api-dev'
 assert td['executionRoleArn']==f'arn:aws:iam::{ACCOUNT}:role/sanctuary-api-dev-execution'
 source=td['containerDefinitions'][0];assert source['image'].startswith(f'{ACCOUNT}.dkr.ecr.{REGION}.amazonaws.com/sanctuary-api-dev:')
 env=[x for x in source['environment'] if x['name'] in ['SANCTUARY_DB_URL','SANCTUARY_DB_USERNAME']]
 assert len(env)==2 and 'sanctuary-dev-db.' in next(x['value'] for x in env if x['name']=='SANCTUARY_DB_URL')
 secret=[x for x in source['secrets'] if x['name']=='SANCTUARY_DB_PASSWORD'];assert len(secret)==1
 with tempfile.TemporaryDirectory(prefix='sanctuary-scripture-import-') as tmp:
  t=pathlib.Path(tmp)
  home=pathlib.Path(subprocess.check_output(['/usr/libexec/java_home','-v','21'],text=True).strip())
  subprocess.run([str(home/'bin/javac'),'--release','21','-d',str(t),str(ROOT/'scripts/admin/SeedSleepScriptureDev.java')],check=True)
  bootstrap='''import java.net.*;import java.nio.file.*;public class Load {public static void main(String[] a){try{var p=Files.createTempFile("content-import-",".jar");try(var s=URI.create(System.getenv("IMPORT_BUNDLE_URL")).toURL().openStream()){Files.copy(s,p,StandardCopyOption.REPLACE_EXISTING);}try(var c=new URLClassLoader(new URL[]{p.toUri().toURL()},ClassLoader.getPlatformClassLoader())){c.loadClass("SeedSleepScriptureDev").getMethod("main",String[].class).invoke(null,(Object)new String[0]);}}catch(Throwable e){System.err.println("CONTENT_IMPORT_FAILED "+e.getClass().getSimpleName());System.exit(1);}}}'''
  (t/'Load.java').write_text(bootstrap);subprocess.run([str(home/'bin/javac'),'--release','21','-d',str(t),str(t/'Load.java')],check=True)
  driver=pathlib.Path.home()/'.m2/repository/org/postgresql/postgresql/42.7.7/postgresql-42.7.7.jar';assert driver.is_file()
  bundle=t/'bundle.jar'
  with zipfile.ZipFile(bundle,'w',zipfile.ZIP_DEFLATED) as z:
   with zipfile.ZipFile(driver) as d:
    for n in d.namelist():
     if n.endswith('/') or n.upper().startswith('META-INF/'):continue
     z.writestr(n,d.read(n))
   for f in t.glob('SeedSleepScriptureDev*.class'):z.write(f,f.name)
   z.writestr('rds-ca.pem',urllib.request.urlopen('https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem',timeout=30).read())
   for e in entries:
    assert e['availability']=='draft' and e['audio_file'] is None and e['kind']=='scripture'
    cover=(PACK/e['cover_file']).read_bytes();assert 0<len(cover)<5*1024*1024
    transcript=e['transcript_en'];assert transcript==(PACK/e['spoken_only_file']).read_text().strip()
    fields={'title':e['title'],'description':e['description_en'],'reference':e['scripture_reference'],'translation':e['bible_translation'],'coverSha256':hashlib.sha256(cover).hexdigest(),'transcriptSha256':hashlib.sha256(transcript.encode()).hexdigest()}
    assert all('\n' not in v and '\r' not in v for v in fields.values())
    prop='\n'.join(k+'='+v.replace('\\','\\\\') for k,v in fields.items())
    z.writestr('records/'+e['slug']+'.properties',prop)
    z.writestr('covers/'+e['slug']+'.jpg',cover);z.writestr('transcripts/'+e['slug']+'.txt',transcript)
  key='sanctuary-dev/content-imports/'+str(uuid.uuid4())+'/bundle.jar'
  upload=subprocess.run(['aws','s3api','put-object','--bucket',BUCKET,'--key',key,'--body',str(bundle),'--server-side-encryption','AES256','--content-type','application/java-archive','--region',REGION,'--output','json'],capture_output=True,text=True)
  if upload.returncode:raise RuntimeError('Private artifact upload failed: '+upload.stderr.strip())
  uploaded=json.loads(upload.stdout)
  assert aws('s3api','head-object',Bucket=BUCKET,Key=key)['ContentLength']==bundle.stat().st_size
  # Presigned URL remains in the private state/task environment, never console output.
  url=subprocess.check_output(['aws','s3','presign','s3://'+BUCKET+'/'+key,'--region',REGION,'--expires-in','3600'],text=True).strip()
  logs=dict(source['logConfiguration']);logs['options']=dict(logs['options']);logs['options']['awslogs-stream-prefix']='content-import'
  command="printf '%s' '"+base64.b64encode((t/'Load.class').read_bytes()).decode()+"' | base64 -d > /tmp/Load.class && exec java -cp /tmp Load"
  container={'name':'Main','image':source['image'],'essential':True,'entryPoint':['/bin/sh','-c'],'command':[command],'environment':env+[{'name':'IMPORT_STAGE','value':'dev'},{'name':'IMPORT_ACTOR','value':identity['Arn']},{'name':'IMPORT_BUNDLE_URL','value':url}],'secrets':secret,'logConfiguration':logs}
  request={'family':FAMILY,'executionRoleArn':td['executionRoleArn'],'networkMode':'awsvpc','requiresCompatibilities':['FARGATE'],'cpu':'512','memory':'1024','containerDefinitions':[container]}
  if td.get('runtimePlatform'):request['runtimePlatform']=td['runtimePlatform']
  state={'bucket':BUCKET,'key':key,'versionId':uploaded.get('VersionId'),'network':svc['networkConfiguration'],'logs':logs['options']['awslogs-group'],'bundleSha256':hashlib.sha256(bundle.read_bytes()).hexdigest(),'tasks':[]}
  save(state)
  state['taskDefinition']=aws('ecs','register-task-definition',**request)['taskDefinition']['taskDefinitionArn'];save(state)
  print(json.dumps({'prepared':True,'stage':'dev','entries':7,'taskDefinition':state['taskDefinition'],'bundleSha256':state['bundleSha256']}),flush=True)
else:
 state=json.loads(a.state.read_text());assert state['bucket']==BUCKET and state['key'].startswith('sanctuary-dev/content-imports/')
 if a.action=='cleanup':
  for task in state.get('tasks',[]):
   info=aws('ecs','describe-tasks',cluster='sanctuary-dev',tasks=[task])['tasks']
   if info and info[0]['lastStatus']!='STOPPED':aws('ecs','stop-task',cluster='sanctuary-dev',task=task,reason='Content import cleanup')
  if state.get('taskDefinition'):aws('ecs','deregister-task-definition',taskDefinition=state['taskDefinition'])
  req={'Bucket':BUCKET,'Key':state['key']}
  if state.get('versionId'):req['VersionId']=state['versionId']
  aws('s3api','delete-object',**req);a.state.unlink();print('Temporary DEV import task definition deactivated and private artifact deleted.')
 else:
  assert FAMILY in state['taskDefinition']
  result=aws('ecs','run-task',cluster='sanctuary-dev',taskDefinition=state['taskDefinition'],launchType='FARGATE',networkConfiguration=state['network'],overrides={'containerOverrides':[{'name':'Main','environment':[{'name':'IMPORT_APPLY','value':'yes' if a.action=='apply' else 'no'}]}]},count=1)
  assert not result.get('failures'), 'Task launch failed'
  arn=result['tasks'][0]['taskArn'];state['tasks'].append(arn);save(state);print('Started '+a.action+' DEV content job: '+arn,flush=True)
  task=None
  for attempt in range(80):
   task=aws('ecs','describe-tasks',cluster='sanctuary-dev',tasks=[arn])['tasks'][0]
   if task['lastStatus']=='STOPPED':break
   if attempt%2==0:print('DEV content job: '+task['lastStatus'],flush=True)
   time.sleep(10)
  assert task and task['lastStatus']=='STOPPED','Task did not finish before timeout; run cleanup'
  stream='content-import/Main/'+arn.split('/')[-1]
  events=aws('logs','get-log-events',logGroupName=state['logs'],logStreamName=stream,startFromHead=True)['events']
  messages=[e['message'] for e in events]
  for line in messages:
   if line.startswith(('SANCTUARY_CONTENT_IMPORT_RESULT','VERIFIED_DRAFT','CONTENT_IMPORT_FAILED')):print(line,flush=True)
  assert task['containers'][0].get('exitCode')==0,'Import job failed; no success claimed'
  results=[json.loads(x.split(' ',1)[1]) for x in messages if x.startswith('SANCTUARY_CONTENT_IMPORT_RESULT ')]
  assert len(results)==1 and results[0]['verified'] and results[0]['entries']==7,'Missing verification receipt'
  receipt=dict(results[0],taskArn=arn,bundleSha256=state['bundleSha256'],verifiedAt=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime()),drafts=[x for x in messages if x.startswith('VERIFIED_DRAFT ')])
  dest=PACK/('DEV-IMPORT-RECEIPT.json' if a.action=='apply' else 'DEV-VALIDATION-RECEIPT.json');dest.write_text(json.dumps(receipt,indent=2)+'\n')
  print('Receipt: '+str(dest),flush=True)
