# GNM Prediction integration for LiveAvatar

## Decision

Replace the hand-built primitive head with Google's GNM Head v4 parametric head. Do not keep adding facial primitives to `AvatarGLView.kt`.

Official upstream:
- https://github.com/google/GNM
- https://google.github.io/GNM/prediction/
- Upstream license: Apache-2.0.

## What GNM Prediction actually provides

The official pipeline is four stages:

1. **GLR** predicts 729 dense 2D face and intraoral landmarks plus per-point uncertainty.
   - `edge_xxs`: TFLite, approximately 33 MB, 448x448 input.
   - `vit_large`: TFLite, approximately 1.6 GB.
2. **GMR** predicts GNM identity (253), expression (383), rotations and translation.
   - `vit_large`: TFLite, approximately 1.9 GB, 252x252 input.
3. **GNM Fitter** refines the parameters using GLR landmarks, anatomical constraints, collision penalties and temporal smoothing. The official implementation is JAX-based.
4. **OpenXR Mapper** maps the 383-D GNM expression vector to 68 OpenXR blendshape weights. The TFLite model is approximately 2.7 MB.

The GNM Shape package evaluates the parametric head mesh from identity, expression, rotations and translation. The mesh includes internal anatomy such as eyeballs, teeth and tongue.

## Android integration constraints

GNM Prediction is published as a Python 3.12+ package. Its official inference backend uses Google's LiteRT compiled-model API; the fitter uses JAX; mesh evaluation uses the GNM Shape implementation. The repository does **not** currently provide a ready-made Android SDK or a drop-in Android avatar renderer.

Therefore, simply adding a TFLite dependency or replacing MediaPipe's 478 landmarks with GLR's 729 landmarks would not produce a GNM 3D head. A correct integration must also evaluate the GNM v4 shape basis and topology, apply expression/pose parameters, and render the resulting mesh.

The A142 Android 16 device can be used for an on-device GLR Edge XXS feasibility test. Its actual inference speed, delegate compatibility and thermal stability must be measured on-device; they are not assumed.

## Planned implementation

### Phase A — remove the fake head as the final avatar
- Keep the existing camera pipeline temporarily as a fallback.
- Add a renderer interface that accepts a real indexed mesh (positions, normals, triangle indices) and named facial controls.
- Add a GNM model/version manifest and model-cache manager; do not bundle the 33 MB+ checkpoints in Git.

### Phase B — GLR Edge XXS on Android
- Integrate the official GLR Edge XXS TFLite checkpoint with the exact preprocessing, tensor names, output decoding and ROI transforms from upstream metadata.
- Validate 729 landmarks against the official Python output on the same test frames.
- Benchmark CPU and available Android GPU/NPU delegates on A142.

### Phase C — GNM Head mesh
- Port or package the GNM v4 Shape evaluator and required model assets for Android.
- Validate vertex topology and facial anatomy against Google's reference output.
- Drive head pose and expression from GNM parameters, not manually placed spheres.

### Phase D — expression and temporal fit
- Run GMR where hardware permits, or evaluate a separate local inference service if it does not.
- Integrate the JAX fitter only in a supported host runtime or replace it with a verified mobile-compatible implementation; do not pretend JAX's Python fitter runs inside the APK.
- Run the 2.7 MB OpenXR Mapper on-device once the 383-D GNM expression vector is available.
- Apply temporal smoothing and eye/tongue post-processing.

## Acceptance criteria

- No separate sphere-based eyes, nose, ears or mouth in the final head.
- GNM topology and anatomy are rendered from the official GNM v4 model.
- Landmark coordinates, expression values and pose are validated against upstream reference outputs.
- Stable front and side views, blink, eye gaze, jaw opening and lip motion.
- APK build and on-device benchmark pass before calling the integration complete.

## Current state

- Added `GnmLandmarkRegressor.kt`, a TensorFlow Lite wrapper for the GLR-Small `[1,448,448,3]` input and `[1,729,2]` / `[1,729,1]` outputs.
- Added a Gradle pre-build task to fetch the ~33 MB GLR-Small v4 checkpoint from the official Hugging Face model repository.
- `FaceTracker` now invokes GLR on a face ROI every third frame while retaining MediaPipe as the initial face detector and fallback.
- The GLR points are currently validated by output shape and reported in the status line; they are **not yet driving the 3D mesh**.
- The existing primitive OpenGL head remains active. GMR, GNM shape evaluation, and mesh deformation are not yet integrated.
- GitHub Actions builds have been triggered for these commits. Do not treat the integration as build-verified until a run completes successfully and the APK is installed and tested on A142.
