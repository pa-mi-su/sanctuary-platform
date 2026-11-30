import contextlib, datetime, importlib.util, io, json, os, pathlib, sys, unittest
from unittest.mock import patch
spec=importlib.util.spec_from_file_location('publisher',pathlib.Path(__file__).with_name('publish-dev.py'))
publisher=importlib.util.module_from_spec(spec);spec.loader.exec_module(publisher)
class PublicationTest(unittest.TestCase):
    def run_cli(self,*args):
        with patch.object(sys,'argv',['publish-dev.py','--start',str(datetime.datetime.now(datetime.timezone.utc).date()),*args]),contextlib.redirect_stdout(io.StringIO()):publisher.main()
    def test_preview_has_no_network_or_writes(self):
        with patch('urllib.request.urlopen',side_effect=AssertionError('Preview contacted API')):self.run_cli()
    def test_missing_session_stops_before_network(self):
        with patch.dict(os.environ,{},clear=True),patch('urllib.request.urlopen',side_effect=AssertionError('Missing session contacted API')),contextlib.redirect_stderr(io.StringIO()):
            with self.assertRaises(SystemExit):self.run_cli('--apply','--reason','Owner review')
    def test_tampered_content_is_rejected(self):
        original=publisher.ROOT
        from tempfile import TemporaryDirectory
        with TemporaryDirectory() as d:
            root=pathlib.Path(d);(root/'content/learning').mkdir(parents=True)
            for name in ['initial-curriculum.en.json','initial-curriculum-review.json']:(root/'content/learning'/name).write_bytes((original/'content/learning'/name).read_bytes())
            content=json.loads((root/'content/learning/initial-curriculum.en.json').read_text());content[0]['title']='Changed'
            (root/'content/learning/initial-curriculum.en.json').write_text(json.dumps(content))
            with patch.object(publisher,'ROOT',root):
                with self.assertRaises(ValueError):publisher.curriculum()
    def test_daily_plan_is_bounded_and_reuses_only_known_questions(self):
        lessons=publisher.curriculum()
        for audience in ['family','explore','deepen']:
            path=[l for l in lessons if l['audience']==audience]
            known={(l['slug'],q['key']) for l in path for q in l['questions']}
            seen=set()
            for day in range(7):
                selected=publisher.daily_selection(path,day)
                self.assertEqual(5,len(set(selected)));self.assertTrue(set(selected)<=known);seen.update(selected)
            self.assertEqual(10,len(seen))
    def test_apply_and_rerun_publish_six_lessons_and_exactly_twenty_one_sets(self):
        rows=[];schedules=[];writes=[]
        class Response:
            def __init__(self,value):self.value=value
            def __enter__(self):return self
            def __exit__(self,*args):pass
            def read(self):return b'' if self.value is None else json.dumps(self.value).encode()
        def http(req,timeout):
            self.assertTrue(req.full_url.startswith(publisher.BASE))
            self.assertEqual('Bearer existing-owner-session',req.headers['Authorization'])
            path=req.full_url[len(publisher.BASE):];body=json.loads(req.data) if req.data else None
            if req.method=='GET':return Response(rows if path.startswith('/lessons') else schedules)
            writes.append(path)
            if path=='/lessons':
                row={'id':str(len(rows)),'state':'draft','lesson':body['lesson'],'editVersion':1,'questionIds':[]};rows.append(row);return Response(row)
            if path.endswith('/publish'):
                self.assertTrue(body['reviewed']);row=next(r for r in rows if r['id']==path.split('/')[2]);row['state']='published';row['questionIds']=[row['id']+'-'+q['key'] for q in row['lesson']['questions']];return Response(row)
            schedules.append(body);return Response(None)
        with patch.dict(os.environ,{'SANCTUARY_ADMIN_TOKEN':'existing-owner-session'}),patch('urllib.request.urlopen',side_effect=http):
            self.run_cli('--apply','--reason','Source checked owner publication')
            self.assertEqual(6,len(rows));self.assertEqual(21,len(schedules));before=len(writes)
            self.run_cli('--apply','--reason','Source checked owner publication')
            self.assertEqual(before,len(writes))
if __name__=='__main__':unittest.main()
