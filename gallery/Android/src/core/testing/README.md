# Testing fakes

FakeHandTracker exposes scripted immutable hand state without camera or native inference. Start enables emissions; stop/close clear hands; emissions after close are ignored. This module deliberately depends on the API under test; production platform/vision modules never depend on testing. Synthetic outputs cannot prove camera alignment or device performance.