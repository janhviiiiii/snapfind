package com.snapfind.read;

import java.awt.image.BufferedImage;
import java.util.List;

/** @param picture what to show for this file, or null if it is plain text */
public record ReadResult(String text, List<Word> words, BufferedImage picture) {}
