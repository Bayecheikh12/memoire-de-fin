#!/bin/sh
# ----------------------------------------------------------------------------
# Licensed to the Apache Software Foundation (ASF) under one
# or more contributor license agreements.  See the NOTICE file
# distributed with this work for additional information
# regarding copyright ownership.  The ASF licenses this file
# to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance
# with the License.  You may obtain a copy of the License at
#
#    https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing,
# software distributed under the License is distributed on an
# "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
# KIND, either express or implied.  See the License for the
# specific language governing permissions and limitations
# under the License.
# ----------------------------------------------------------------------------

# ----------------------------------------------------------------------------
# Apache Maven Wrapper startup batch script, version 3.2.0
# ----------------------------------------------------------------------------

if [ -z "$MAVEN_SKIP_RC" ] ; then
  if [ -f /etc/mavenrc ] ; then
    . /etc/mavenrc
  fi
  if [ -f "$HOME/.mavenrc" ] ; then
    . "$HOME/.mavenrc"
  fi
fi

# OS specific support.
case "$(uname)" in
CYGWIN*) CYGWIN=true ;;
MINGW*) MINGW=true ;;
Darwin*)
  darwin=true
  if [ -z "$JAVA_HOME" ]; then
    if [ -x "/usr/libexec/java_home" ]; then
      JAVA_HOME=$(/usr/libexec/java_home)
      export JAVA_HOME
    else
      JAVA_HOME="/Library/Java/Home"
      export JAVA_HOME
    fi
  fi
  ;;
esac

if [ -z "$JAVA_HOME" ]; then
  javaExecutable="$(which javac)"
  if [ -n "$javaExecutable" ] && ! [ "$(expr "$javaExecutable" : '\([^ ]*\)')" = "no" ]; then
    readLink=$(readlink -f "$javaExecutable" 2>/dev/null || readlink "$javaExecutable")
    javaHome="$(dirname "$readLink")"
    javaHome=$(expr "$javaHome" : '\(.*\)/bin')
    JAVA_HOME="$javaHome"
    export JAVA_HOME
  fi
fi

if [ -z "$JAVACMD" ]; then
  if [ -n "$JAVA_HOME" ]; then
    if [ -x "$JAVA_HOME/jre/sh/java" ]; then
      JAVACMD="$JAVA_HOME/jre/sh/java"
    else
      JAVACMD="$JAVA_HOME/bin/java"
    fi
  else
    JAVACMD="$(\unset -f command 2>/dev/null; \command -v java)"
  fi
fi

if [ ! -x "$JAVACMD" ] ; then
  echo "Error: JAVA_HOME [$JAVA_HOME] is not defined correctly, or the java executable in PATH is not executable." >&2
  exit 1
fi

if [ -z "$JAVA_HOME" ] ; then
  echo "Warning: JAVA_HOME environment variable is not set."
fi

# traverses directory structure from process work directory to filesystem root
# first directory with .mvn subdirectory is considered project base directory
find_maven_basedir() {
  if [ -z "$1" ]; then
    echo "Path not specified to find_maven_basedir"
    return 1
  fi

  basedir="$1"
  wdir="$1"
  while [ "$wdir" != '/' ]; do
    if [ -d "$wdir"/.mvn ]; then
      basedir=$wdir
      break
    fi
    if [ -d "$wdir" ]; then
      wdir=$(cd "$wdir/.." || exit 1; pwd)
    fi
  done
  printf '%s' "$(cd "$basedir" || exit 1; pwd)"
}

find_file_argument_basedir() {
  if [ -z "$1" ]; then
    echo "Path not specified to find_file_argument_basedir"
    return 1
  fi
  wdir=$(find_maven_basedir "$1")
  printf '%s' "$wdir"
}

BASE_DIR=$(find_file_argument_basedir "$(pwd)")
if [ -z "$BASE_DIR" ]; then
  exit 1
fi

##########################################################################################
# Extension to allow automatically downloading the maven-wrapper.jar from Maven-central
# This allows using the maven wrapper in projects that prohibit checking in binary data.
##########################################################################################
wrapperJarPath="$BASE_DIR/.mvn/wrapper/maven-wrapper.jar"
if [ -r "$wrapperJarPath" ]; then
  if [ -n "$MVNW_VERBOSE" ]; then
    echo "Found $wrapperJarPath"
  fi
else
  if [ -n "$MVNW_VERBOSE" ]; then
    echo "Couldn't find $wrapperJarPath, downloading it ..."
  fi
  if [ -n "$MVNW_REPOURL" ]; then
    wrapperUrl="$MVNW_REPOURL/org/apache/maven/wrapper/maven-wrapper/3.2.0/maven-wrapper-3.2.0.jar"
  else
    wrapperUrl="https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.2.0/maven-wrapper-3.2.0.jar"
  fi
  while IFS="=" read -r key value; do
    case "$key" in wrapperUrl) wrapperUrl="$value" ;;
    esac
  done < "$BASE_DIR/.mvn/wrapper/maven-wrapper.properties"
  if [ -n "$MVNW_VERBOSE" ]; then
    echo "Downloading from: $wrapperUrl"
  fi
  wrapperJarPath="$BASE_DIR/.mvn/wrapper/maven-wrapper.jar"
  if $cygwin; then
    wrapperJarPath=$(cygpath --path --windows "$wrapperJarPath")
  fi

  if command -v wget > /dev/null; then
    QUIET_OPT=""
    if [ -z "$MVNW_VERBOSE" ]; then QUIET_OPT="--quiet"; fi
    if wget $QUIET_OPT "$wrapperUrl" -O "$wrapperJarPath"; then
      :
    else
      echo "Failed to download $wrapperUrl" >&2
      exit 1
    fi
  elif command -v curl > /dev/null; then
    QUIET_OPT=""
    if [ -z "$MVNW_VERBOSE" ]; then QUIET_OPT="--silent"; fi
    if curl $QUIET_OPT -o "$wrapperJarPath" "$wrapperUrl" -f -L; then
      :
    else
      echo "Failed to download $wrapperUrl" >&2
      exit 1
    fi
  else
    echo "Could not find wget or curl, please install one" >&2
    exit 1
  fi
fi

# This allows to use the maven wrapper in projects that strictly require maven mvnw.cmd files
case "$JAVACMD" in
*/jre/bin/java) JAVA_OPTS="$JAVA_OPTS -Dmaven.multiModuleProjectDirectory=$BASE_DIR" ;;
esac

WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain

exec "$JAVACMD" \
  $JVM_CONFIG_MAVEN_PROPS \
  $MAVEN_OPTS \
  $MAVEN_DEBUG_OPTS \
  -classpath "$wrapperJarPath" \
  "-Dmaven.multiModuleProjectDirectory=${BASE_DIR}" \
  ${WRAPPER_LAUNCHER} $MAVEN_CONFIG "$@"
