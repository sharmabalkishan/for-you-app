# Narrow, idempotent registration for existing off-Play signed Android app.
import json,time,urllib.request,urllib.error
import google.auth
from google.auth.transport.requests import Request
creds,_=google.auth.default(scopes=['https://www.googleapis.com/auth/cloud-platform']);creds.refresh(Request())
project='for-you-f6027';number='869563328434';app='1:869563328434:android:7b7f2c2d526a7bb39c66ab';cert='84c1f15953e00a3bb785bfdd0b9454664820f309ff4ef89024b83de16be66e84'
def req(label,url,method='GET',body=None):
    h={'Authorization':'Bearer '+creds.token,'Content-Type':'application/json'}
    try:
        with urllib.request.urlopen(urllib.request.Request(url,headers=h,method=method,data=json.dumps(body).encode() if body is not None else None),timeout=30) as r:return json.load(r)
    except urllib.error.HTTPError as e:
        try: d=json.load(e).get('error',{})
        except Exception:d={}
        print(label,'HTTP',e.code,d.get('status','unknown'),[x.get('reason') for x in d.get('details',[]) if isinstance(x,dict) and x.get('reason')]);raise SystemExit(1)
p='https://firebaseappcheck.googleapis.com/v1/projects/'+number
c=req('certificate registration',f'https://firebase.googleapis.com/v1beta1/projects/{project}/androidApps/{app}/sha')
assert any(str(x.get('shaHash','')).replace(':','').lower()==cert for x in c.get('certificates',[])), 'Permanent certificate not registered; abort'
a=req('AI enforcement',p+'/services/firebaseml.googleapis.com')
assert a.get('enforcementMode')=='ENFORCED','App Check enforcement not confirmed; abort'
rec=req('existing reCAPTCHA',p+'/apps/'+app+'/recaptchaEnterpriseConfig')
assert rec.get('siteKey'),'No existing reCAPTCHA registration; abort'
url=p+'/apps/'+app+'/playIntegrityConfig';current=req('Play Integrity registration',url)
desiredApp=dict(current.get('appIntegrity',{}),allowUnrecognizedVersion=True)
desiredDevice=dict(current.get('deviceIntegrity',{}),minDeviceRecognitionLevel='MEETS_DEVICE_INTEGRITY')
if desiredApp!=current.get('appIntegrity',{}) or desiredDevice!=current.get('deviceIntegrity',{}):
    assert current.get('appIntegrity',{}).get('allowUnrecognizedVersion',False)==False and current.get('deviceIntegrity',{}).get('minDeviceRecognitionLevel','NO_INTEGRITY')=='NO_INTEGRITY','Unexpected changed integrity policy; abort'
service='https://serviceusage.googleapis.com/v1/projects/'+number+'/services/playintegrity.googleapis.com'
state=req('Play Integrity API state',service).get('state')
if state=='DISABLED':
    # Default Standard Play Integrity quota only; no billing account or quota increase.
    req('Enable free Play Integrity',service+':enable','POST',{})
    for _ in range(20):
        time.sleep(3)
        if req('Verify default Play Integrity API',service).get('state')=='ENABLED':break
    else:raise SystemExit('Play Integrity enable not confirmed')
elif state!='ENABLED':raise SystemExit('Unexpected API state')
if desiredApp!=current.get('appIntegrity',{}) or desiredDevice!=current.get('deviceIntegrity',{}):
    req('Register off-Play device integrity',url+'?updateMask=appIntegrity,deviceIntegrity','PATCH',{'appIntegrity':desiredApp,'deviceIntegrity':desiredDevice})
after=req('verify Play Integrity registration',url)
assert after.get('appIntegrity',{}).get('allowUnrecognizedVersion') is True and after.get('deviceIntegrity',{}).get('minDeviceRecognitionLevel')=='MEETS_DEVICE_INTEGRITY','Registration not confirmed'
assert req('verify reCAPTCHA unchanged',p+'/apps/'+app+'/recaptchaEnterpriseConfig').get('siteKey')==rec.get('siteKey'),'Unexpected reCAPTCHA change'
assert req('verify AI enforcement unchanged',p+'/services/firebaseml.googleapis.com').get('enforcementMode')=='ENFORCED'
print('Existing signed off-Play app: Play Integrity enabled, minimum MEETS_DEVICE_INTEGRITY, AI App Check remains ENFORCED, reCAPTCHA unchanged. No billing, no data writes, no calls.')
