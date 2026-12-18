# Voice labelling ride

Data for the combined voice detector (helmet mic only: its sound over the last 1.5 s,
a pretrained sound model, the voice detector with and without wind removed, and the
shape of the voice; plus the speed). The engine mic plays no part.

Tested on the 16 Dec ride (139 marked talks, audio it wasn't trained on): 131–132 talks
caught, 9–11 false starts; today's app catches 123 with 68 false starts. Not yet all talk
and no false starts: the models have one ride to learn from, with only 11 talks above
60 km/h. This ride fills that gap.

## Before the ride

- Two mics on Stereo, the helmet mic in its usual place, the usual helmet.
- Phone charged. The usual settings (the voice dial doesn't matter for this).

## The ride (about 25 minutes of recording)

Start a recording by hand ("record") at a stop and stop it at the next stop, so every
second is recorded, quiet included. Never touch the phone while moving.

In each speed band, about 2 minutes, alternating roughly 30 s talking and 30 s quiet:

| Band | Where |
|---|---|
| Stopped | at a signal, engine idling |
| 0–20 km/h | traffic, crawling |
| 20–40 km/h | town roads |
| 40–60 km/h | main roads |
| 60–80 km/h | open road |
| 80+ km/h | open road, only where it's safe |

While talking, mix the ways you talk:
- normal talking, as to a camera;
- slow talking, and quiet talking;
- short words: "yes", "wow", "look at that";
- singing, humming, laughing;
- blowing into the mic, coughing, clearing your throat (the rider wants these to start a video too).

While quiet, let ordinary riding sounds happen: traffic, horns, wind, breathing.

## After the ride

- In the video viewer, mark every stretch of talk, as on 16 Dec (a second off is fine). Mark blowing, coughing and throat-clearing as talk too.
- Export the ride and send it.

## Then

1. Retrain the combined model on 16 Dec plus this ride.
2. Test it on a normal ride it has never heard, with talk marked.
3. Into the app only when that ride shows every talk caught and no false starts.
4. Each marked ride after that is added and the model retrained for the next APK.
