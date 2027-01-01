# send.pl <signals> <command>... runs the program, sends each signal when it
# prints "ready" or "slow", and prints its output and how it ended. `-HUP` is a
# signal that the program is told to ignore before it starts.
use strict;
use warnings;

my @signals = split /,/, shift;
pipe(my $in, my $held) or die "pipe: $!";
pipe(my $read, my $write) or die "pipe: $!";
my $pid = fork() // die "fork: $!";
if ($pid == 0) {
    $SIG{$_} = 'DEFAULT' for qw(HUP INT TERM);
    for (@signals) { $SIG{$1} = 'IGNORE' if /^-(.*)/ }
    open(STDIN, '<&', $in) && open(STDOUT, '>&', $write) or die "open: $!";
    close $_ for $in, $held, $read, $write;
    exec @ARGV or die "exec: $!";
}
close $write;
while (my $line = <$read>) {
    print $line;
    next unless $line =~ /^(ready|slow)$/ && @signals;
    my $signal = shift @signals;
    if ($signal =~ s/^-//) {
        kill $signal, $pid;
        $signal = shift @signals;
    }
    kill $signal, $pid;
}
waitpid $pid, 0;
print $? & 127 ? "signal " . ($? & 127) . "\n" : "status " . ($? >> 8) . "\n";
