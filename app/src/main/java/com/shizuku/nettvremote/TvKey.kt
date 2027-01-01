package com.shizuku.nettvremote

/** Remote control buttons and the Android key codes they send. */
enum class TvKey(val code: Int) {
    Home(3), Back(4), Menu(82), Power(26),
    Up(19), Down(20), Left(21), Right(22), Ok(23),
    VolumeUp(24), VolumeDown(25), Mute(164),
    ChannelUp(166), ChannelDown(167),
    PlayPause(85), Rewind(89), FastForward(90),
    Enter(66), Backspace(67),
    Digit0(7), Digit1(8), Digit2(9), Digit3(10), Digit4(11),
    Digit5(12), Digit6(13), Digit7(14), Digit8(15), Digit9(16);

    companion object {
        fun digit(number: Int): TvKey = entries.first { it.code == Digit0.code + number }
    }
}
