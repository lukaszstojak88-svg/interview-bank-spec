package com.interviewbank.common.constant;

/** Application-wide string constants: URL paths, view names, model attributes and message keys. */
public final class AppConsts {

    private AppConsts() {
    }

    /** URL paths and redirects. */
    public static final class Paths {
        public static final String DRAW = "/draw";
        public static final String SETS = "/sets";
        public static final String SET = "/sets/{id}";
        public static final String SET_REPLACE = "/sets/{id}/items/{questionId}/replace";
        public static final String SET_EXPORT_MD = "/sets/{id}/export.md";
        public static final String SET_EXPORT_JSON = "/sets/{id}/export.json";
        public static final String API_SETS = "/api/question-sets";
        public static final String API_SET_BY_ID = "/api/question-sets/{id}";
        public static final String API_DRAW = "/draw";
        public static final String API_ID = "/{id}";
        public static final String API_REPLACE = "/{id}/items/{questionId}/replace";
        public static final String API_EXPORT = "/{id}/export";
        public static final String REDIRECT_SETS = "redirect:/sets/";

        private Paths() {
        }
    }

    /** Thymeleaf view names. */
    public static final class Views {
        public static final String DRAW_FORM = "draw/form";
        public static final String SET_DETAIL = "sets/detail";
        public static final String SET_LIST = "sets/list";

        private Views() {
        }
    }

    /** Model attribute names. */
    public static final class Attributes {
        public static final String FORM = "form";
        public static final String SET = "set";
        public static final String CATEGORY_NAMES = "categoryNames";
        public static final String CATEGORIES = "categories";
        public static final String BANK_EMPTY = "bankEmpty";
        public static final String DIFFICULTIES = "difficulties";
        public static final String LANGUAGES = "languages";
        public static final String PAGE = "page";
        public static final String PREV_URL = "prevUrl";
        public static final String NEXT_URL = "nextUrl";

        private Attributes() {
        }
    }

    /** Validation error codes used with {@code BindingResult}. */
    public static final class ErrorCodes {
        public static final String NO_QUESTIONS = "no-questions";
        public static final String NOT_FOUND = "not-found";

        private ErrorCodes() {
        }
    }

    /** Message bundle keys. */
    public static final class Messages {
        public static final String ERROR_CATEGORY_NOT_FOUND = "error.category.not-found";
        public static final String ERROR_QUESTION_NOT_FOUND = "error.question.not-found";
        public static final String ERROR_DRAW_NO_QUESTIONS = "error.draw.no-questions";
        public static final String ERROR_SET_NOT_FOUND = "error.set.not-found";
        public static final String ERROR_SET_ITEM_NOT_FOUND = "error.set.item-not-found";
        public static final String ERROR_SET_NO_REPLACEMENT = "error.set.no-replacement";
        public static final String ERROR_SET_REPLACE_CONFLICT = "error.set.replace-conflict";
        public static final String SET_REPLACED = "set.replaced";
        public static final String WARNING_CATEGORY_EMPTY = "draw.warning.category-empty";
        public static final String WARNING_CATEGORY_SHORT = "draw.warning.category-short";
        public static final String WARNING_DIFFICULTY_SHORT = "draw.warning.difficulty-short";
        public static final String WARNING_SET_SHORT = "draw.warning.set-short";
        public static final String DIFFICULTY_PREFIX = "difficulty.";

        private Messages() {
        }
    }
}
