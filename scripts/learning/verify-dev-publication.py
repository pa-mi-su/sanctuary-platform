#!/usr/bin/env python3
"""Read back exact DEV curriculum, daily selections and owner audit records.
Uses existing operator AWS access for read-only PostgreSQL queries over verified TLS.
Never publishes content, reads session secrets, or changes any member records.
"""
import argparse, datetime, importlib.util, json, os, pathlib, subprocess, tempfile, urllib.request
ROOT=pathlib.Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('publisher',pathlib.Path(__file__).with_name('publish-dev.py'))
publisher=importlib.util.module_from_spec(spec);spec.loader.exec_module(publisher)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--start',type=datetime.date.fromisoformat,required=True)
    p.add_argument('--output',type=pathlib.Path,required=True)
    a=p.parse_args()
    def aws(*args):
        result=subprocess.run(['aws',*args,'--region','us-east-1','--output','json'],capture_output=True,text=True)
        if result.returncode:raise RuntimeError('DEV metadata/credential read failed; no database changes made')
        return json.loads(result.stdout)
    if aws('sts','get-caller-identity')['Account']!='160885294528':raise RuntimeError('Unexpected AWS account')
    instance=aws('rds','describe-db-instances','--db-instance-identifier','sanctuary-dev-db')['DBInstances'][0]
    secret=json.loads(aws('secretsmanager','get-secret-value','--secret-id',instance['MasterUserSecret']['SecretArn'])['SecretString'])
    lessons=publisher.curriculum()
    slugs=','.join("'"+l['slug'].replace("'","''")+"'" for l in lessons)
    with tempfile.TemporaryDirectory(prefix='sanctuary-learning-readback-') as directory:
        ca=pathlib.Path(directory)/'rds.pem';urllib.request.urlretrieve('https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem',ca)
        env=dict(os.environ,PGPASSWORD=secret['password'],PGSSLMODE='verify-full',PGSSLROOTCERT=str(ca),PGCONNECT_TIMEOUT='10')
        def query(sql):
            result=subprocess.run(['psql','-h',instance['Endpoint']['Address'],'-p',str(instance['Endpoint']['Port']),'-U',secret['username'],'-d','sanctuary','-X','-A','-t','-v','ON_ERROR_STOP=1','-c',sql],env=env,capture_output=True,text=True)
            if result.returncode:raise RuntimeError('DEV read-only publication query failed')
            return json.loads(result.stdout)
        rows=query("SELECT coalesce(json_agg(t),'[]'::json) FROM (SELECT l.id,l.slug,l.state,l.body,l.reviewed_by,(SELECT json_agg(json_build_object('id',q.id,'body',q.body) ORDER BY q.ordinal) FROM learning_questions q WHERE q.lesson_id=l.id) AS questions FROM learning_lessons l WHERE l.slug IN ("+slugs+") AND l.state='published') t")
        by_slug={r['slug']:r for r in rows}
        if len(by_slug)!=6:raise RuntimeError('Expected six published initial lessons')
        for lesson in lessons:
            row=by_slug[lesson['slug']]
            if row['body']!=lesson or [q['body'] for q in row['questions']]!=lesson['questions']:raise RuntimeError('Published content differs from checked bundle: '+lesson['slug'])
        start=a.start.isoformat();end=(a.start+datetime.timedelta(days=6)).isoformat()
        sets=query(f"SELECT coalesce(json_agg(t),'[]'::json) FROM (SELECT day,audience,question_ids FROM learning_daily_sets WHERE day BETWEEN '{start}'::date AND '{end}'::date) t")
        indexed={(s['day'],s['audience']):s['question_ids'] for s in sets}
        ids={(slug,q['body']['key']):q['id'] for slug,row in by_slug.items() for q in row['questions']}
        for offset in range(7):
            day=(a.start+datetime.timedelta(days=offset)).isoformat()
            for audience in ['family','explore','deepen']:
                selected=publisher.daily_selection([l for l in lessons if l['audience']==audience],offset)
                if indexed.get((day,audience))!=[ids[q] for q in selected]:raise RuntimeError('Daily selection differs: '+day+' '+audience)
        lesson_ids=','.join("'"+str(row['id'])+"'" for row in rows)
        audit=query("SELECT json_build_object('lessonPublications',count(*) FILTER(WHERE reason LIKE 'Initial DEV curriculum:%'),'dailyPublications',count(*) FILTER(WHERE reason LIKE 'Initial DEV daily coverage:%' OR reason LIKE 'Initial DEV seven-day coverage:%'),'actors',count(DISTINCT actor_sub)) FROM admin_content_audit WHERE entity='learning' AND ((reason LIKE 'Initial DEV curriculum:%' AND record_id IN ("+lesson_ids+")) OR ((reason LIKE 'Initial DEV daily coverage:%' OR reason LIKE 'Initial DEV seven-day coverage:%') AND after_value->>'day' BETWEEN '"+start+"' AND '"+end+"'))")
        reviewers={r['reviewed_by'] for r in rows}
        if None in reviewers or len(reviewers)!=1 or audit['lessonPublications']!=6 or audit['dailyPublications']!=21 or audit['actors']!=1:raise RuntimeError('Owner publication audit was incomplete')
        schema=query("SELECT json_agg(version ORDER BY installed_rank) FROM flyway_schema_history WHERE version IN ('28','29','30','31','32','33') AND success")
        if set(schema)!={'28','29','30','31','32','33'}:raise RuntimeError('Learning migrations incomplete')
    report={'environment':'DEV','checkedAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'publishedLessons':6,'publishedExercises':30,'lessonsPerPath':2,'dailySets':21,'firstUtcDate':start,'lastUtcDate':end,'exactContentAndQuestionOrderVerified':True,'exactDailySelectionsVerified':True,'ownerPublicationAudits':audit['lessonPublications']+audit['dailyPublications'],'singleAuthenticatedOwnerRecorded':True,'learningMigrations':schema,'reusesReviewedQuestions':True,'productionChanged':False}
    a.output.write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report,indent=2))
if __name__=='__main__':main()
