| Engine / model | WER | CER | Mean decode | p95 decode | RTF | Peak RSS | Model size |
|---|---|---|---|---|---|---|---|
| quran-asr-small-int8 | 0.0% | 0.0% | 89 ms | 96 ms | 0.017 | n/a | 34 MB |

**Caveat:** the bench reciter (Mishary Alafasy) is very likely in the model's
training data. This 0.0% is a parity check, not a generalization score. The
model card's held-out numbers are 4.49% WER / 2.17% CER overall, 0.69% on
unseen studio reciters, and 10.45% on phone recordings.
