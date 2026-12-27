package java.lang;

import java.io.FileDescriptor;

/**
 * No program can install one, so {@link System#getSecurityManager} always gives null, and what a
 * program does when it has one never runs. There is no policy that these methods could ask.
 */
public class SecurityManager {
    public SecurityManager() {}

    private static native void stop(String what);

    protected Class<?>[] getClassContext() {
        stop("SecurityManager.getClassContext");
        return null;
    }

    public Object getSecurityContext() {
        stop("SecurityManager.getSecurityContext");
        return null;
    }

    public ThreadGroup getThreadGroup() {
        return Thread.currentThread().getThreadGroup();
    }

    public void checkAccept(String host, int port) {
        stop("SecurityManager.checkAccept");
    }

    public void checkAccess(Thread t) {
        stop("SecurityManager.checkAccess");
    }

    public void checkAccess(ThreadGroup g) {
        stop("SecurityManager.checkAccess");
    }

    public void checkConnect(String host, int port) {
        stop("SecurityManager.checkConnect");
    }

    public void checkConnect(String host, int port, Object context) {
        stop("SecurityManager.checkConnect");
    }

    public void checkCreateClassLoader() {
        stop("SecurityManager.checkCreateClassLoader");
    }

    public void checkDelete(String file) {
        stop("SecurityManager.checkDelete");
    }

    public void checkExec(String cmd) {
        stop("SecurityManager.checkExec");
    }

    public void checkExit(int status) {
        stop("SecurityManager.checkExit");
    }

    public void checkLink(String lib) {
        stop("SecurityManager.checkLink");
    }

    public void checkListen(int port) {
        stop("SecurityManager.checkListen");
    }

    public void checkPackageAccess(String pkg) {
        stop("SecurityManager.checkPackageAccess");
    }

    public void checkPackageDefinition(String pkg) {
        stop("SecurityManager.checkPackageDefinition");
    }

    public void checkPrintJobAccess() {
        stop("SecurityManager.checkPrintJobAccess");
    }

    public void checkPropertiesAccess() {
        stop("SecurityManager.checkPropertiesAccess");
    }

    public void checkPropertyAccess(String key) {
        stop("SecurityManager.checkPropertyAccess");
    }

    public void checkRead(FileDescriptor fd) {
        stop("SecurityManager.checkRead");
    }

    public void checkRead(String file) {
        stop("SecurityManager.checkRead");
    }

    public void checkRead(String file, Object context) {
        stop("SecurityManager.checkRead");
    }

    public void checkSecurityAccess(String target) {
        stop("SecurityManager.checkSecurityAccess");
    }

    public void checkSetFactory() {
        stop("SecurityManager.checkSetFactory");
    }

    public void checkWrite(FileDescriptor fd) {
        stop("SecurityManager.checkWrite");
    }

    public void checkWrite(String file) {
        stop("SecurityManager.checkWrite");
    }
}
