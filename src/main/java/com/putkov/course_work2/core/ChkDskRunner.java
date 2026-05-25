package com.putkov.course_work2.core;

public class ChkDskRunner {

    public String runCheck(String drive) throws Exception {
        return CommandExecutor.execute("chkdsk " + drive, 60);
    }

    public String runFixOffline(String drive) throws Exception {
        return CommandExecutor.execute("chkdsk " + drive + " /f", 30);
    }
}