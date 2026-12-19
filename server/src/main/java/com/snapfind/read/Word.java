package com.snapfind.read;

/** A word and where it sits in the picture, as fractions of the width and height (0 to 1). */
public record Word(String t, double x, double y, double w, double h) {}
