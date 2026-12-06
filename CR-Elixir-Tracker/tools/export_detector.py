from pathlib import Path
from ultralytics import YOLO

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
ASSETS.mkdir(parents=True, exist_ok=True)

weights = ROOT / "build" / "best.pt"
weights.parent.mkdir(parents=True, exist_ok=True)

model = YOLO(str(weights))
exported = model.export(
    format="onnx",
    imgsz=800,
    opset=12,
    simplify=False,
    dynamic=False,
    half=False,
)
exported_path = Path(exported)
target = ASSETS / "arena_detector.onnx"
if exported_path.resolve() != target.resolve():
    target.write_bytes(exported_path.read_bytes())

names = model.names
if isinstance(names, dict):
    ordered = [names[i] for i in sorted(names)]
else:
    ordered = list(names)
(ASSETS / "arena_classes.txt").write_text("\n".join(map(str, ordered)), encoding="utf-8")
print(f"Exported {len(ordered)} labels to {target}")
