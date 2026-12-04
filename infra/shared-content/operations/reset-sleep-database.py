#!/usr/bin/env python3
"""Explicit scoped sleep-content reset in an existing environment VPC. Never deploys API.
prepare -> plan -> apply -> cleanup. State contains private signed helper URL; do not commit.
"""
import argparse,base64,hashlib,json,os,pathlib,subprocess,tempfile,time,urllib.request,uuid,zipfile
ROOT=pathlib.Path(__file__).resolve().parents[3]
ACCOUNT='160885294528';REGION='us-east-1';BUCKET=f'cdk-hnb659fds-assets-{ACCOUNT}-{REGION}'
p=argparse.ArgumentParser();p.add_argument('mode',choices=['prepare','plan','apply','cleanup']);p.add_argument('--stage',required=True,choices=['dev','prod']);p.add_argument('--state',required=True,type=pathlib.Path);a=p.parse_args()
def aws(service,operation,**values):
 r=subprocess.run(['aws',service,operation,'--region',REGION,'--output','json','--cli-input-json',json.dumps(values)],capture_output=True,text=True)
 if r.returncode:raise RuntimeError(f'AWS {service} {operation} failed (private details suppressed)')
 return json.loads(r.stdout) if r.stdout.strip() else {}
def save(s):a.state.write_text(json.dumps(s));os.chmod(a.state,0o600)
assert aws('sts','get-caller-identity')['Account']==ACCOUNT,'Wrong account'
family='sanctuary-'+a.stage+'-sleep-library-reset'
if a.mode=='prepare':
 assert not a.state.exists(),'State already exists'
 service='sanctuary-api-dev' if a.stage=='dev' else 'sanctuary-api-prod-standard'
 svc=aws('ecs','describe-services',cluster='sanctuary-'+a.stage,services=[service])['services'][0]
 td=aws('ecs','describe-task-definition',taskDefinition=svc['taskDefinition'])['taskDefinition']
 assert td['family']=='sanctuary-'+a.stage+'-sanctuary-api-'+a.stage
 source=next(c for c in td['containerDefinitions'] if c['name']=='Main')
 env=[e for e in source['environment'] if e['name'] in ['SANCTUARY_DB_URL','SANCTUARY_DB_USERNAME']];assert len(env)==2
 secret=[e for e in source['secrets'] if e['name']=='SANCTUARY_DB_PASSWORD'];assert len(secret)==1
 with tempfile.TemporaryDirectory(prefix='sleep-reset-') as temp:
  t=pathlib.Path(temp);java=pathlib.Path(subprocess.check_output(['/usr/libexec/java_home','-v','21'],text=True).strip())
  subprocess.run([str(java/'bin/javac'),'--release','21','-d',str(t),str(ROOT/'infra/shared-content/operations/ResetSleepDatabase.java')],check=True)
  loader='''import java.net.*;import java.nio.file.*;import java.util.*;public class LoadReset {public static void main(String[] args)throws Exception{Path jar=Files.createTempFile("reset-",".jar");try(var in=URI.create(System.getenv("RESET_BUNDLE_URL")).toURL().openStream()){Files.copy(in,jar,StandardCopyOption.REPLACE_EXISTING);}String sha=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));if(!sha.equals(System.getenv("RESET_BUNDLE_SHA")))throw new IllegalStateException("Helper digest mismatch");try(var loader=new URLClassLoader(new URL[]{jar.toUri().toURL()},ClassLoader.getPlatformClassLoader())){loader.loadClass("ResetSleepDatabase").getMethod("main",String[].class).invoke(null,(Object)new String[0]);}}}'''
  (t/'LoadReset.java').write_text(loader);subprocess.run([str(java/'bin/javac'),'--release','21','-d',str(t),str(t/'LoadReset.java')],check=True)
  driver=pathlib.Path.home()/'.m2/repository/org/postgresql/postgresql/42.7.7/postgresql-42.7.7.jar';assert driver.is_file()
  bundle=t/'helper.jar'
  with zipfile.ZipFile(bundle,'w',zipfile.ZIP_DEFLATED) as z:
   with zipfile.ZipFile(driver) as d:
    for n in d.namelist():
     if not n.endswith('/') and not n.upper().startswith('META-INF/'):z.writestr(n,d.read(n))
   z.write(t/'ResetSleepDatabase.class','ResetSleepDatabase.class')
   z.writestr('rds-ca.pem',urllib.request.urlopen('https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem',timeout=30).read())
  key='sanctuary-'+a.stage+'/sleep-library-reset/'+str(uuid.uuid4())+'/helper.jar'
  r=subprocess.run(['aws','s3api','put-object','--region',REGION,'--bucket',BUCKET,'--key',key,'--body',str(bundle),'--server-side-encryption','AES256','--output','json'],capture_output=True,text=True);assert r.returncode==0,'Helper upload failed'
  version=json.loads(r.stdout).get('VersionId')
  url=subprocess.check_output(['aws','s3','presign','s3://'+BUCKET+'/'+key,'--expires-in','3600','--region',REGION],text=True).strip()
  command="printf '%s' '"+base64.b64encode((t/'LoadReset.class').read_bytes()).decode()+"' | base64 -d > /tmp/LoadReset.class && exec java -cp /tmp LoadReset"
  logs=dict(source['logConfiguration']);logs['options']=dict(logs['options']);logs['options']['awslogs-stream-prefix']='sleep-reset'
  env += [{'name':'RESET_STAGE','value':a.stage},{'name':'RESET_BUNDLE_URL','value':url},{'name':'RESET_BUNDLE_SHA','value':hashlib.sha256(bundle.read_bytes()).hexdigest()}]
  container={'name':'Main','image':source['image'],'essential':True,'entryPoint':['/bin/sh','-c'],'command':[command],'environment':env,'secrets':secret,'logConfiguration':logs}
  request={'family':family,'executionRoleArn':td['executionRoleArn'],'networkMode':'awsvpc','requiresCompatibilities':['FARGATE'],'cpu':'512','memory':'1024','containerDefinitions':[container]}
  if td.get('runtimePlatform'):request['runtimePlatform']=td['runtimePlatform']
  s={'stage':a.stage,'key':key,'version':version,'network':svc['networkConfiguration'],'logs':logs['options']['awslogs-group'],'tasks':[],'sourceTaskDefinition':svc['taskDefinition']};save(s)
  s['taskDefinition']=aws('ecs','register-task-definition',**request)['taskDefinition']['taskDefinitionArn'];save(s)
  print('Prepared '+a.stage+' scoped reset helper',flush=True)
else:
 s=json.loads(a.state.read_text());assert s['stage']==a.stage and s['key'].startswith('sanctuary-'+a.stage+'/sleep-library-reset/') and family in s['taskDefinition']
 if a.mode=='cleanup':
  for arn in s['tasks']:
   task=aws('ecs','describe-tasks',cluster='sanctuary-'+a.stage,tasks=[arn])['tasks'][0]
   if task['lastStatus']!='STOPPED':aws('ecs','stop-task',cluster='sanctuary-'+a.stage,task=arn,reason='Sleep reset cleanup')
  aws('ecs','deregister-task-definition',taskDefinition=s['taskDefinition'])
  req={'Bucket':BUCKET,'Key':s['key']}
  if s.get('version'):req['VersionId']=s['version']
  aws('s3api','delete-object',**req);a.state.unlink();print('Cleaned '+a.stage+' helper',flush=True)
 else:
  if a.mode=='apply':assert s.get('planned'),'Run plan first'
  r=aws('ecs','run-task',cluster='sanctuary-'+a.stage,taskDefinition=s['taskDefinition'],launchType='FARGATE',networkConfiguration=s['network'],overrides={'containerOverrides':[{'name':'Main','environment':[{'name':'RESET_APPLY','value':'yes' if a.mode=='apply' else 'no'}]}]},count=1)
  assert not r.get('failures');arn=r['tasks'][0]['taskArn'];s['tasks'].append(arn);save(s)
  print('Started '+a.stage+' '+a.mode,flush=True)
  for attempt in range(60):
   task=aws('ecs','describe-tasks',cluster='sanctuary-'+a.stage,tasks=[arn])['tasks'][0]
   if task['lastStatus']=='STOPPED':break
   if attempt%6==0:print(a.stage+' helper '+task['lastStatus'],flush=True)
   time.sleep(5)
  assert task['lastStatus']=='STOPPED','Timed out; inspect task before retry'
  events=aws('logs','get-log-events',logGroupName=s['logs'],logStreamName='sleep-reset/Main/'+arn.split('/')[-1],startFromHead=True)['events']
  results=[e['message'] for e in events if e['message'].startswith('RESET_RESULT ')]
  assert task['containers'][0].get('exitCode')==0 and len(results)==1,'Reset helper failed; no success claimed'
  print(results[0],flush=True)
  s['planned']=True;save(s)
  dest=ROOT/'infra/shared-content'/('sleep-reset-'+a.stage+'-'+a.mode+'.json')
  dest.write_text(json.dumps({'stage':a.stage,'mode':a.mode,'result':results[0],'taskArn':arn,'sourceTaskDefinition':s['sourceTaskDefinition'],'at':time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime())},indent=2)+'\n')
