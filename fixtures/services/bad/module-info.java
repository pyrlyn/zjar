/** Its classes change after javac has checked this. */
module bad {
    requires api;
    provides api.Service with bad.Hidden, bad.Unrelated, bad.WrongResult, bad.Shut, bad.Gone, bad.Empty, bad.Thrower, bad.Checked, bad.Unready, bad.Shape, bad.Outer.Inside, bad.Outer.Face, bad.Many;
}
