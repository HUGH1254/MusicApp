package com.example.bc;

public class Song {
    private String path;
    private String title;
    private String artist;

    public Song(String path, String title, String artist) {
        this.path = path;
        this.title = title;
        this.artist = artist;
    }

    public String getPath() { return path; }
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
}