package java.util;

public interface SortedSet<E> extends Set<E> {
    Comparator<? super E> comparator();

    SortedSet<E> subSet(E fromElement, E toElement);

    SortedSet<E> headSet(E toElement);

    SortedSet<E> tailSet(E fromElement);

    E first();

    E last();

    default Spliterator<E> spliterator() {
        return new Spliterators.OfIterator<>(this, null, 0, Spliterator.DISTINCT | Spliterator.SORTED | Spliterator.ORDERED | Spliterator.SIZED | Spliterator.SUBSIZED) {
            public Comparator<? super E> getComparator() {
                return comparator();
            }
        };
    }
}
