package com.example.urlshortener;


import com.example.urlshortener.controller.UrlControllerTest;
import com.example.urlshortener.service.UrlServiceTest;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;

@Suite
@SuiteDisplayName("URL Shortener - service and controller tests")
@SelectClasses({UrlServiceTest.class, UrlControllerTest.class})
class UrlShortenerTestSuite {
}