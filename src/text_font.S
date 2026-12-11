#ifdef RX_GEEK_LCD
.section .rodata.rx_screen_font,"a",@progbits
.balign 4
.global rx_screen_font
rx_screen_font:
.incbin "assets/receiver-text.fnt"
#endif
