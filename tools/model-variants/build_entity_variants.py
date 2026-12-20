"""Build the entity-model variant asset set.

All variants reuse the ORIGINAL weights byte-for-byte through one shared ONNX external-data file;
only the shape constants and the anchor/stride tables baked for the 640x384 canvas are regenerated.
Output directory layout (shipped under assets/pyla/models/entity_variants/):
  entity_weights.bin, entity_<W>x<H>.onnx ..., manifest.json
"""
import hashlib, json, os, sys
import numpy as np
import onnx
from onnx import numpy_helper as nh
from onnx.external_data_helper import convert_model_to_external_data

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'assets', 'pyla', 'models', 'mainInGameModel.onnx')
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'entity_variants')
WEIGHTS = 'entity_weights.bin'
VARIANTS = [(640, 384), (512, 288), (448, 256)]  # (W, H)
def sha(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def anchors(levels):
    pts, st = [], []
    for h, w, s in levels:
        sx = np.arange(w, dtype=np.float32) + 0.5
        sy = np.arange(h, dtype=np.float32) + 0.5
        yy, xx = np.meshgrid(sy, sx, indexing='ij')
        pts.append(np.stack([xx.ravel(), yy.ravel()], 0))
        st.append(np.full(h * w, s, np.float32))
    return np.concatenate(pts, 1)[None], np.concatenate(st)[None]


def main():
    os.makedirs(OUT, exist_ok=True)
    full = onnx.load(SRC)
    assert [d.dim_value for d in full.graph.output[0].type.tensor_type.shape.dim] == [1, 13, 5040]
    assert [d.dim_value for d in full.graph.input[0].type.tensor_type.shape.dim] == [1, 3, 384, 640]
    a0, s0 = anchors([(48, 80, 8), (24, 40, 16), (12, 20, 32)])
    # Pose26 exports spatial constants as Constant nodes, not initializers.
    base_path = os.path.join(OUT, '_base.onnx')
    weights_path = os.path.join(OUT, WEIGHTS)
    if os.path.exists(weights_path):
        os.remove(weights_path)
    convert_model_to_external_data(full, all_tensors_to_one_file=True, location=WEIGHTS, size_threshold=4096)
    onnx.save(full, base_path)
    weights_sha = sha(weights_path)

    manifest = {'schema': 1, 'source_sha256': sha(SRC), 'weights': WEIGHTS,
                'weights_sha256': weights_sha, 'weights_bytes': os.path.getsize(weights_path), 'variants': []}
    for W, H in VARIANTS:
        m = onnx.load(base_path, load_external_data=False)
        g = m.graph
        by = {i.name: i.attribute[0].t for i in g.node if i.op_type == "Constant"}
        levels = [(H // s, W // s, s) for s in (8, 16, 32)]
        n = sum(h * w for h, w, _ in levels)
        h32, w32, _ = levels[2]

        def put(name, original, replacement):
            previous = nh.to_array(by[name])
            assert np.array_equal(previous, original), name
            by[name].CopyFrom(nh.from_array(np.asarray(replacement, dtype=previous.dtype)))

        for block in ('/model.10/m/m.0/attn/', '/model.22/m.0/m.0.1/attn/'):
            put(block + 'Constant', [1, 2, 128, 240], [1, 2, 128, h32 * w32])
            for i in (2, 3):
                put(block + f'Constant_{i}', [1, 128, 12, 20], [1, 128, h32, w32])
        a, s = anchors(levels)
        for i in (15, 16):
            put(f'/model.23/Constant_{i}', a0, a)
        put('/model.23/Constant_24', a0[0], a[0])
        for i in (18, 25):
            put(f'/model.23/Constant_{i}', s0, s)
        for prop in m.metadata_props:
            if prop.key == 'imgsz':
                prop.value = str([H, W])
        d = g.input[0].type.tensor_type.shape.dim
        d[2].dim_value = H
        d[3].dim_value = W
        g.output[0].type.tensor_type.shape.dim[2].dim_value = n
        del g.value_info[:]
        name = f'entity_{W}x{H}.onnx'
        path = os.path.join(OUT, name)
        onnx.save(m, path)  # external references are preserved untouched
        assert sha(weights_path) == weights_sha, 'weights file must never be rewritten'
        onnx.checker.check_model(path)
        manifest['variants'].append({'file': name, 'width': W, 'height': H, 'anchors': n,
                                     'sha256': sha(path), 'bytes': os.path.getsize(path)})
    os.remove(base_path)
    with open(os.path.join(OUT, 'manifest.json'), 'w') as f:
        json.dump(manifest, f, indent=1)
    print(json.dumps(manifest, indent=1))


if __name__ == '__main__':
    main()