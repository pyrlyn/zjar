package com.example;

import java.util.EventListener;
import java.util.EventListenerProxy;
import java.util.EventObject;
import java.util.Observable;
import java.util.Observer;

/** Observers, which are told from the last one to the first, and events with their listeners. */
@SuppressWarnings("deprecation")
public class Main {
    static class Value extends Observable {
        void set(Object value, boolean change) {
            if (change) setChanged();
            System.out.println(hasChanged() + " " + countObservers());
            notifyObservers(value);
            System.out.println(hasChanged());
        }

        void forget() {
            setChanged();
            clearChanged();
            notifyObservers();
        }
    }

    static class Named implements Observer {
        final String name;

        Named(String name) {
            this.name = name;
        }

        public void update(Observable o, Object arg) {
            System.out.println(name + " " + arg + " " + o.countObservers() + " " + o.hasChanged());
            if (arg instanceof Observer) o.deleteObserver((Observer) arg);
        }

        public boolean equals(Object o) {
            return o instanceof Named && ((Named) o).name.equals(name);
        }

        public int hashCode() {
            return name.hashCode();
        }
    }

    interface Click extends EventListener {
        void clicked(Event e);
    }

    static class Event extends EventObject {
        private static final long serialVersionUID = 1L;

        Event(Object source) {
            super(source);
        }

        String text() {
            return source + "!";
        }
    }

    static class OnlyLeft extends EventListenerProxy<Click> implements Click {
        OnlyLeft(Click listener) {
            super(listener);
        }

        public void clicked(Event e) {
            if (e.getSource().equals("left")) getListener().clicked(e);
        }
    }

    public static void main(String[] args) {
        Value v = new Value();
        Named one = new Named("one"), two = new Named("two");
        v.addObserver(one);
        v.addObserver(two);
        v.addObserver(new Named("one"));
        v.set(1, true);
        v.set(2, false);
        v.set(one, true);
        v.set(null, true);
        v.forget();
        v.deleteObserver(null);
        v.deleteObserver(new Named("two"));
        v.set(3, true);
        v.addObserver(one);
        v.deleteObservers();
        v.set(4, true);
        try {
            v.addObserver(null);
        } catch (NullPointerException e) {
            System.out.println("null observer");
        }
        Click click = new OnlyLeft(e -> System.out.println(e.text() + " " + e));
        click.clicked(new Event("left"));
        click.clicked(new Event("right"));
        try {
            new Event(null);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }
}
