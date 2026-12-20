import numpy as np,onnxruntime as ort, json,hashlib
from pathlib import Path
root=Path(__file__).resolve().parents[2]/'app/src/main/assets/pyla/models'
v=root/'entity_variants'
manifest=json.loads((v/'manifest.json').read_text())
def digest(f):return hashlib.sha256(f.read_bytes()).hexdigest()
assert digest(root/'mainInGameModel.onnx')==manifest['source_sha256']
assert digest(v/manifest['weights'])==manifest['weights_sha256']
opts=ort.SessionOptions();opts.intra_op_num_threads=2
print('CPU ORT',ort.__version__)
def run(p,w,h):
    m=ort.InferenceSession(str(p),opts,providers=['CPUExecutionProvider'])
    i,=m.get_inputs();assert i.shape==[1,3,h,w]
    result=m.run(None,{i.name:np.random.default_rng(42).random(i.shape,dtype=np.float32)})
    print(p.name,[x.shape for x in result]);assert all(np.isfinite(x).all() for x in result)
    return result
full,=run(root/'mainInGameModel.onnx',640,384)
for spec in manifest['variants']:
    p=v/spec['file'];assert digest(p)==spec['sha256']
    result,=run(p,spec['width'],spec['height']);assert result.shape==(1,13,spec['anchors'])
    if spec['width']==640:np.testing.assert_allclose(full,result,rtol=1e-5,atol=1e-5)
    assert np.all((result[:,4:10]>=0)&(result[:,4:10]<=1))
terrain=run(root/'tileDetector.onnx',832,480)
assert {x.dtype.name for x in terrain}=={'uint8','float32'} and all(x.shape==(1,480,832) for x in terrain)
