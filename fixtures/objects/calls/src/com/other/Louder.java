package com.other;

import com.example.Loud;

/** Overrides the method in Shape too, through the one in Loud. */
public class Louder extends Loud {
    @Override
    public int hidden() {
        return 21;
    }
}
