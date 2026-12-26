# The rider's voice model: retraining

Helmet mic only. `cref.py` is the streaming reference that `VoiceModel.kt` must match;
`cfeat.py` is the same thing vectorised, to extract training features from an export
(`python3 cfeat.py <export dir> features.npy`, needs `yamnet.tflite` in `../models/`
relative to the script, ffmpeg, numpy, scipy, ai-edge-litert).

`train.py` is the script used on 21 Dec 2026 (16 Dec ride, 139 marked talks). It also needs
the labels/gate replay from the analysis scratch (`y6.npy`, `gate.py`); adapt the paths when
retraining. Its output `voice_trees.bin` goes to `app/src/main/assets/`; update the expected
numbers in `VoiceModelTest` from a run of `cref.Combined` on the test signal.

Each marked ride: extract, add to the training set, retrain, re-test on a ride left out.
