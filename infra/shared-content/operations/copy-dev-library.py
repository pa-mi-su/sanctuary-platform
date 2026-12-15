#!/usr/bin/env python3
"""Run the guarded shared-library copy/readback inside DEV's existing VPC.
prepare -> copy -> verify -> cleanup. Never opens DB networking or changes PROD.
"""
import argparse,base64,hashlib,json,os,pathlib,subprocess,tempfile,urllib.request,uuid,time,zipfile
ROOT=pathlib.Path(__file__).resolve().parents[3]
ACCOUNT='160885294528';REGION='us-east-1';ARTIFACT_BUCKET=f'cdk-hnb659fds-assets-{ACCOUNT}-{REGION}'
CONTENT_BUCKET='sanctuary-shared-content-160885294528-use1';FAMILY='sanctuary-dev-shared-library-copy'
p=argparse.ArgumentParser();p.add_argument('mode',choices=['prepare','copy','verify','cleanup']);p.add_argument('--state',required=True,type=pathlib.Path);a=p.parse_args()
def aws(service,operation,**values):
 result=subprocess.run(['aws',service,operation,'--region',REGION,'--output','json','--cli-input-json',json.dumps(values)],capture_output=True,text=True)
 if result.returncode:raise RuntimeError('AWS '+service+' '+operation+' failed; private details suppressed')
 return json.loads(result.stdout) if result.stdout.strip() else {}
def save(state):
 a.state.write_text(json.dumps(state));os.chmod(a.state,0o600)
identity=aws('sts','get-caller-identity');assert identity['Account']==ACCOUNT,'Wrong AWS account'
if a.mode=='prepare':
 assert not a.state.exists(),'State already exists'
 service=aws('ecs','describe-services',cluster='sanctuary-dev',services=['sanctuary-api-dev'])['services'][0]
 td=aws('ecs','describe-task-definition',taskDefinition=service['taskDefinition'])['taskDefinition']
 assert td['family']=='sanctuary-dev-sanctuary-api-dev' and td['taskRoleArn']==f'arn:aws:iam::{ACCOUNT}:role/sanctuary-api-dev-task'
 source=next(c for c in td['containerDefinitions'] if c['name']=='Main')
 environment={e['name']:e['value'] for e in source['environment']}
 assert environment.get('SANCTUARY_SHARED_CONTENT_BUCKET')==CONTENT_BUCKET and environment.get('SANCTUARY_SHARED_CONTENT_ENABLED')=='false','Wait for the compatible disabled DEV deployment'
 env=[e for e in source['environment'] if e['name'] in ['SANCTUARY_DB_URL','SANCTUARY_DB_USERNAME']]
 assert len(env)==2 and environment['SANCTUARY_DB_URL']=='jdbc:postgresql://sanctuary-dev-db.cwh6808ko1sb.us-east-1.rds.amazonaws.com:5432/sanctuary'
 secret=[e for e in source['secrets'] if e['name']=='SANCTUARY_DB_PASSWORD'];assert len(secret)==1
 with tempfile.TemporaryDirectory(prefix='shared-copy-') as temp:
  root=pathlib.Path(temp);java=pathlib.Path(subprocess.check_output(['/usr/libexec/java_home','-v','21'],text=True).strip())
  subprocess.run([str(java/'bin/javac'),'--release','21','-d',str(root),str(ROOT/'infra/shared-content/operations/CopySharedLibraryDev.java')],check=True)
  loader='''import java.net.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;public class LoadShared {public static void main(String[] args){try{Path root=Files.createTempDirectory("shared-runtime-");List<URL> urls=new ArrayList<>();try(ZipFile jar=new ZipFile("/app/sanctuary-api.jar")){var entries=jar.entries();while(entries.hasMoreElements()){var e=entries.nextElement();String name=e.getName();if(e.isDirectory()||!(name.startsWith("BOOT-INF/classes/")||name.startsWith("BOOT-INF/lib/")))continue;Path target=root.resolve(name).normalize();if(!target.startsWith(root))throw new IllegalStateException();Files.createDirectories(target.getParent());try(var in=jar.getInputStream(e)){Files.copy(in,target);}if(name.startsWith("BOOT-INF/lib/")&&name.endsWith(".jar"))urls.add(target.toUri().toURL());}}urls.add(0,root.resolve("BOOT-INF/classes").toUri().toURL());Path helper=root.resolve("helper.jar");try(var in=URI.create(System.getenv("SHARED_COPY_BUNDLE_URL")).toURL().openStream()){Files.copy(in,helper);}String sha=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(helper)));if(!sha.equals(System.getenv("SHARED_COPY_BUNDLE_SHA")))throw new IllegalStateException();urls.add(helper.toUri().toURL());try(var classes=new URLClassLoader(urls.toArray(URL[]::new),ClassLoader.getPlatformClassLoader())){Thread.currentThread().setContextClassLoader(classes);classes.loadClass("CopySharedLibraryDev").getMethod("main",String[].class).invoke(null,(Object)new String[0]);}}catch(Throwable e){System.err.println("SHARED_LOADER_FAILED "+e.getClass().getSimpleName());System.exit(1);}}}'''
  (root/'LoadShared.java').write_text(loader);subprocess.run([str(java/'bin/javac'),'--release','21','-d',str(root),str(root/'LoadShared.java')],check=True)
  bundle=root/'helper.jar'
  with zipfile.ZipFile(bundle,'w',zipfile.ZIP_DEFLATED) as z:
   for file in root.glob('CopySharedLibraryDev*.class'):z.write(file,file.name)
   z.writestr('rds-ca.pem',urllib.request.urlopen('https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem',timeout=30).read())
  key='sanctuary-dev/shared-library-copy/'+str(uuid.uuid4())+'/helper.jar'
  result=subprocess.run(['aws','s3api','put-object','--region',REGION,'--bucket',ARTIFACT_BUCKET,'--key',key,'--body',str(bundle),'--server-side-encryption','AES256','--output','json'],capture_output=True,text=True)
  assert result.returncode==0,'Private helper upload failed'
  uploaded=json.loads(result.stdout)
  url=subprocess.check_output(['aws','s3','presign','s3://'+ARTIFACT_BUCKET+'/'+key,'--expires-in','3600','--region',REGION],text=True).strip()
  logs=dict(source['logConfiguration']);logs['options']=dict(logs['options']);logs['options']['awslogs-stream-prefix']='shared-copy'
  command="printf '%s' '"+base64.b64encode((root/'LoadShared.class').read_bytes()).decode()+"' | base64 -d > /tmp/LoadShared.class && exec java -cp /tmp LoadShared"
  env += [{'name':'SANCTUARY_SHARED_CONTENT_BUCKET','value':CONTENT_BUCKET},{'name':'SHARED_COPY_BUNDLE_URL','value':url},{'name':'SHARED_COPY_BUNDLE_SHA','value':hashlib.sha256(bundle.read_bytes()).hexdigest()},{'name':'SHARED_COPY_STAGE','value':'dev'},{'name':'SHARED_COPY_ACTOR','value':identity['Arn']}]
  container={'name':'Main','image':source['image'],'entryPoint':['/bin/sh','-c'],'command':[command],'essential':True,'environment':env,'secrets':secret,'logConfiguration':logs}
  request={'family':FAMILY,'executionRoleArn':td['executionRoleArn'],'taskRoleArn':td['taskRoleArn'],'networkMode':'awsvpc','requiresCompatibilities':['FARGATE'],'cpu':'1024','memory':'2048','containerDefinitions':[container]}
  if td.get('runtimePlatform'):request['runtimePlatform']=td['runtimePlatform']
  state={'artifactBucket':ARTIFACT_BUCKET,'artifactKey':key,'artifactVersion':uploaded.get('VersionId'),'network':service['networkConfiguration'],'logGroup':logs['options']['awslogs-group'],'tasks':[],'sourceTaskDefinition':service['taskDefinition'],'sourceImage':source['image']};save(state)
  state['taskDefinition']=aws('ecs','register-task-definition',**request)['taskDefinition']['taskDefinitionArn'];save(state)
  print('Prepared guarded DEV copy/readback task',flush=True)
else:
 state=json.loads(a.state.read_text());assert state['artifactBucket']==ARTIFACT_BUCKET and state['artifactKey'].startswith('sanctuary-dev/shared-library-copy/')
 if a.mode=='cleanup':
  for arn in state['tasks']:
   task=aws('ecs','describe-tasks',cluster='sanctuary-dev',tasks=[arn])['tasks'][0]
   if task['lastStatus']!='STOPPED':aws('ecs','stop-task',cluster='sanctuary-dev',task=arn,reason='Shared content copy cleanup')
  aws('ecs','deregister-task-definition',taskDefinition=state['taskDefinition'])
  values={'Bucket':ARTIFACT_BUCKET,'Key':state['artifactKey']}
  if state.get('artifactVersion'):values['VersionId']=state['artifactVersion']
  aws('s3api','delete-object',**values);a.state.unlink();print('Temporary helper and task definition cleaned up',flush=True)
 else:
  assert FAMILY in state['taskDefinition']
  result=aws('ecs','run-task',cluster='sanctuary-dev',taskDefinition=state['taskDefinition'],launchType='FARGATE',networkConfiguration=state['network'],overrides={'containerOverrides':[{'name':'Main','environment':[{'name':'SHARED_COPY_MODE','value':a.mode}]}]},count=1)
  assert not result.get('failures'),'Task launch failed'
  arn=result['tasks'][0]['taskArn'];state['tasks'].append(arn);save(state);print('Started DEV '+a.mode+' task '+arn,flush=True)
  for attempt in range(90):
   task=aws('ecs','describe-tasks',cluster='sanctuary-dev',tasks=[arn])['tasks'][0]
   if task['lastStatus']=='STOPPED':break
   if attempt%3==0:print('DEV task '+task['lastStatus'],flush=True)
   time.sleep(10)
  assert task['lastStatus']=='STOPPED','Task timed out; use cleanup'
  events=aws('logs','get-log-events',logGroupName=state['logGroup'],logStreamName='shared-copy/Main/'+arn.split('/')[-1],startFromHead=True)['events']
  messages=[e['message'] for e in events]
  for message in messages:
   if message.startswith(('VERIFIED_SHARED_MEDIA ','SHARED_COPY_RESULT ','SHARED_COPY_FAILED ','SHARED_LOADER_FAILED ')):print(message,flush=True)
  assert task['containers'][0].get('exitCode')==0,'DEV copy/readback failed; do not activate'
  results=[json.loads(x.split(' ',1)[1]) for x in messages if x.startswith('SHARED_COPY_RESULT ')]
  assert len(results)==1 and results[0]['verified'] and results[0]['sourceUnchanged'],'Missing verified receipt'
  receipt=dict(results[0],taskArn=arn,sourceTaskDefinition=state['sourceTaskDefinition'],sourceImage=state['sourceImage'],verifiedAt=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime()),media=[x for x in messages if x.startswith('VERIFIED_SHARED_MEDIA ')])
  dest=ROOT/'infra/shared-content'/('dev-copy-receipt.json' if a.mode=='copy' else 'dev-readback-receipt.json');dest.write_text(json.dumps(receipt,indent=2)+'\n');print('Verified receipt saved: '+str(dest),flush=True)
