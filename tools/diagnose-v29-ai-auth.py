import json, os, re, urllib.request, urllib.error, urllib.parse
import xml.etree.ElementTree as ET
import google.auth
from google.auth.transport.requests import Request
creds,_=google.auth.default(scopes=['https://www.googleapis.com/auth/cloud-platform'])
creds.refresh(Request())
project='for-you-f6027'; number='869563328434'; app='1:869563328434:android:7b7f2c2d526a7bb39c66ab'; package='com.aistudio.foryou.app'
config=json.load(open('app/google-services.json'))
assert config['project_info']['project_id']==project
client=next(c for c in config['client'] if c['client_info']['mobilesdk_app_id']==app)
site=ET.parse('app/src/main/res/values/firebase_applet_config.xml').find("./string[@name='recaptcha_site_key']").text
api_key=client['api_key'][0]['current_key']
def get(label,url):
  req=urllib.request.Request(url,headers={'Authorization':'Bearer '+creds.token,'Accept':'application/json'})
  try:
    with urllib.request.urlopen(req,timeout=30) as res: return res.status,json.load(res)
  except urllib.error.HTTPError as e:
    try: err=json.load(e).get('error',{})
    except Exception: err={}
    print(label, 'HTTP', e.code, 'status',err.get('status','unknown'), 'reason',[x.get('reason') for x in err.get('details',[]) if isinstance(x,dict) and x.get('reason')])
    return e.code,{}
  except Exception as e:
    print(label, type(e).__name__);return 0,{}
base='https://firebaseappcheck.googleapis.com/v1'
status,data=get('AI App Check enforcement',f'{base}/projects/{number}/services/firebaseml.googleapis.com')
if status==200: print('AI App Check baseline=',data.get('enforcementMode'),'replay=',data.get('replayProtection'))
status,data=get('reCAPTCHA registration',f'{base}/projects/{number}/apps/{app}/recaptchaEnterpriseConfig')
if status==200:
  print('reCAPTCHA configured=',bool(data.get('siteKey')),'app site key matches=',data.get('siteKey')==site,'minScore=',data.get('riskAnalysis',{}).get('minValidScore','default'))
  if data.get('siteKey'):
    status,key=get('reCAPTCHA Android key',f"https://recaptchaenterprise.googleapis.com/v1/projects/{project}/keys/{data['siteKey']}")
    if status==200:
      a=key.get('androidSettings',{});print('Android key package matches=',package in a.get('allowedPackageNames',[]),'allowAll=',a.get('allowAllPackageNames',False),'Android key=',bool(a))
status,billing=get('billing',f'https://cloudbilling.googleapis.com/v1/projects/{project}/billingInfo')
if status==200:print('Billing enabled=',billing.get('billingEnabled'))
for service in ['firebaseappcheck.googleapis.com','firebasevertexai.googleapis.com','generativelanguage.googleapis.com','recaptchaenterprise.googleapis.com']:
  status,data=get(service,f'https://serviceusage.googleapis.com/v1/projects/{number}/services/{service}')
  if status==200:print(service,'state=',data.get('state'))
status,data=get('Firebase client API key lookup','https://apikeys.googleapis.com/v2/keys:lookupKey?'+urllib.parse.urlencode({'keyString':api_key}))
if status==200 and data.get('name'):
  status,key=get('Firebase client API key restrictions','https://apikeys.googleapis.com/v2/'+data['name'])
  if status==200:
    q=key.get('restrictions',{});print('Key Android restriction=',bool(q.get('androidKeyRestrictions')),'allowed package matches=',any(a.get('packageName')==package for a in q.get('androidKeyRestrictions',{}).get('allowedApplications',[])),'AI-related API targets=',[a.get('service') for a in q.get('apiTargets',[]) if a.get('service') in ['firebasevertexai.googleapis.com','firebaseappcheck.googleapis.com','generativelanguage.googleapis.com','recaptchaenterprise.googleapis.com']],'targets restricted=',bool(q.get('apiTargets')))
print('Read-only diagnostic finished; no messages, API keys, secrets, tokens or personal records printed.')
