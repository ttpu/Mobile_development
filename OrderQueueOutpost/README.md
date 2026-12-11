# Order Queue Outpost

Android Studio project for SMD Assignment 5. Built with Kotlin, Android SDK views, Kotlin Coroutines and `Channel<Int>(capacity = 25)`.

## Requirements covered

- Initial screen title, description and Start button.
- Producer emits order IDs 1–50 every 250 ms.
- Consumer processes orders after a random 100–249 ms delay.
- Pause cancels only the consumer; producer continues.
- Channel capacity is 25. When it is full, later orders are held in a FIFO overflow buffer so production continues and the UI can show overflow.
- Queue counter, percentage, green/yellow/red progress fill and animated overflow warning.
- Start resumes consumption and the queue drains.

## Open and run

1. Extract/open this `OrderQueueOutpost` folder in Android Studio.
2. Allow Gradle sync and install the Android SDK 35 platform if prompted.
3. Run the `app` configuration on an emulator or Android device.

The project uses only Android platform UI components plus Kotlin Coroutines. No third-party UI libraries are used.
