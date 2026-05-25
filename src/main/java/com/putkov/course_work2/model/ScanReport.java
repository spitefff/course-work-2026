package com.putkov.course_work2.model;
import java.util.List;

public class ScanReport {

    private String drive;
    private List<ErrorRecord> errors;

    private String summary;

    public ScanReport(String drive, List<ErrorRecord> errors, String summary) {
        this.drive = drive;
        this.errors = errors;
        this.summary = summary;
    }

    public String getDrive() { return drive; }
    public List<ErrorRecord> getErrors() { return errors; }
    public String getSummary() { return summary; }
}